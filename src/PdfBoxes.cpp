#include "PdfBoxes.h"
#include <cstdint>
#include <cstdlib>
#include <list>
#include <map>
#include <unordered_map>
#include <utility>
#include <vector>

namespace eo
{
	namespace
	{
		using Text = std::string_view;
		const size_t NONE = Text::npos;

		bool IsSpace(char c) { return c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\f' || c == '\0'; }
		bool IsDigit(char c) { return c >= '0' && c <= '9'; }
		bool IsRegular(char c) { return !IsSpace(c) && Text("()<>[]{}/%").find(c) == NONE; }

		size_t SkipSpace(Text text, size_t at)
		{
			while (at < text.size() && (IsSpace(text[at]) || text[at] == '%'))
			{
				if (text[at] == '%')
					while (at < text.size() && text[at] != '\n' && text[at] != '\r')
						++at;
				else
					++at;
			}
			return at;
		}

		bool StartsWith(Text text, size_t at, Text word) { return text.compare(at, word.size(), word) == 0; }

		// A whole number at the place, which moves after it
		bool ReadNumber(Text text, size_t& at, uint64_t& number)
		{
			size_t from = at;
			number = 0;
			for (; at < text.size() && IsDigit(text[at]) && at - from < 18; ++at)
				number = number * 10 + (text[at] - '0');
			return at > from;
		}

		// "8 0 R" at the place, which moves after it
		bool ReadReference(Text text, size_t& at, uint64_t& number)
		{
			uint64_t generation;
			size_t end = at;
			if (!ReadNumber(text, end, number) || end >= text.size() || !IsSpace(text[end]))
				return false;
			end = SkipSpace(text, end);
			if (!ReadNumber(text, end, generation) || end >= text.size() || !IsSpace(text[end]))
				return false;
			end = SkipSpace(text, end);
			if (end >= text.size() || text[end] != 'R' || (end + 1 < text.size() && IsRegular(text[end + 1])))
				return false;
			at = end + 1;
			return true;
		}

		// Where the value that starts at the place ends, NONE if it isn't one
		size_t ValueEnd(Text text, size_t at, int depth = 0)
		{
			if (at >= text.size() || depth > 100)
				return NONE;
			char c = text[at];
			if (c == '(')
			{
				int open = 0;
				for (; at < text.size(); ++at)
				{
					if (text[at] == '\\')
						++at;
					else if (text[at] == '(')
						++open;
					else if (text[at] == ')' && --open == 0)
						return at + 1;
				}
				return NONE;
			}
			bool isDictionary = StartsWith(text, at, "<<");
			if (c == '<' && !isDictionary)
			{
				size_t end = text.find('>', at);
				return end == NONE ? NONE : end + 1;
			}
			if (isDictionary || c == '[')
			{
				Text close = isDictionary ? ">>" : "]";
				at = SkipSpace(text, at + close.size());
				while (at < text.size() && !StartsWith(text, at, close))
				{
					at = ValueEnd(text, at, depth + 1);
					if (at == NONE)
						return NONE;
					at = SkipSpace(text, at);
				}
				return at < text.size() ? at + close.size() : NONE;
			}
			uint64_t number;
			if (IsDigit(c) && ReadReference(text, at, number))
				return at;
			size_t end = c == '/' ? at + 1 : at;
			while (end < text.size() && IsRegular(text[end]))
				++end;
			return end > at ? end : NONE;
		}

		// A dictionary's values by their names, as they are in its text
		std::map<Text, Text> Values(Text dictionary)
		{
			std::map<Text, Text> values;
			if (!StartsWith(dictionary, 0, "<<"))
				return values;
			size_t at = SkipSpace(dictionary, 2);
			while (at < dictionary.size() && dictionary[at] == '/')
			{
				size_t nameEnd = ValueEnd(dictionary, at);
				size_t from = nameEnd == NONE ? NONE : SkipSpace(dictionary, nameEnd);
				size_t end = from == NONE ? NONE : ValueEnd(dictionary, from);
				if (end == NONE)
					break;
				values[dictionary.substr(at + 1, nameEnd - at - 1)] = dictionary.substr(from, end - from);
				at = SkipSpace(dictionary, end);
			}
			return values;
		}

		uint64_t NumberOf(const std::map<Text, Text>& values, Text name)
		{
			auto found = values.find(name);
			uint64_t number = 0;
			size_t at = 0;
			return found != values.end() && ReadNumber(found->second, at, number) && at == found->second.size() ? number : 0;
		}

		struct Object
		{
			Text value;
			uint64_t generation;
		};

		class File
		{
		public:
			File(Text pdf, const std::function<std::string(Text)>& inflate) : m_pdf(pdf), m_inflate(inflate) {}

			std::string Update()
			{
				// Offsets are counted from the start
				if (!StartsWith(m_pdf, 0, "%PDF-") || !ReadTrailer())
					return "";
				ReadObjects();
				std::map<uint64_t, std::string> pages;
				for (const auto& object : m_objects)
				{
					std::string page = PageWithBoxes(object.second.value);
					if (!page.empty())
						pages[object.first] = std::move(page);
				}
				return pages.empty() ? "" : Write(pages);
			}

		private:
			// The last trailer: of a table, or of a stream
			bool ReadTrailer()
			{
				size_t start = m_pdf.rfind("startxref");
				if (start == NONE)
					return false;
				start = SkipSpace(m_pdf, start + 9);
				if (!ReadNumber(m_pdf, start, m_lastTable) || m_lastTable >= m_pdf.size())
					return false;
				size_t at = SkipSpace(m_pdf, m_lastTable);
				m_isStream = !StartsWith(m_pdf, at, "xref");
				if (m_isStream)
				{
					uint64_t number;
					if (!ReadNumber(m_pdf, at, number))
						return false;
					at = m_pdf.find("obj", at);
					if (at == NONE || at - m_lastTable > 40)
						return false;
					at += 3;
				}
				else
				{
					at = m_pdf.find("trailer", at);
					if (at == NONE)
						return false;
					at += 7;
				}
				at = SkipSpace(m_pdf, at);
				size_t end = ValueEnd(m_pdf, at);
				if (end == NONE)
					return false;
				m_trailer = Values(m_pdf.substr(at, end - at));
				m_size = NumberOf(m_trailer, "Size");
				return m_size > 0 && m_trailer.count("Root") && (!m_isStream || m_trailer.count("W"));
			}

			// All of the file, the last of each number. In the order of the file, without its table
			void ReadObjects()
			{
				for (size_t at = 0; (at = m_pdf.find("obj", at)) != NONE;)
				{
					size_t numberAt = at, value = SkipSpace(m_pdf, at + 3), end;
					uint64_t number, generation;
					if (!ReadHead(numberAt, number, generation) || (end = ValueEnd(m_pdf, value)) == NONE)
					{
						at += 3;
						continue;
					}
					Text text = m_pdf.substr(value, end - value);
					m_objects[number] = { text, generation };
					at = SkipSpace(m_pdf, end);
					if (StartsWith(m_pdf, at, "stream"))
						at = ReadStream(text, at + 6);
				}
			}

			// "12 0 " before the place
			bool ReadHead(size_t at, uint64_t& number, uint64_t& generation)
			{
				uint64_t* numbers[] = { &generation, &number };
				for (uint64_t* one : numbers)
				{
					size_t end = at;
					while (end > 0 && IsSpace(m_pdf[end - 1]))
						--end;
					size_t from = end;
					while (from > 0 && IsDigit(m_pdf[from - 1]))
						--from;
					at = from;
					if (!ReadNumber(m_pdf, from, *one) || from != end)
						return false;
				}
				return true;
			}

			// A stream's end; the objects in it, if it is of them
			size_t ReadStream(Text dictionary, size_t at)
			{
				if (at < m_pdf.size() && m_pdf[at] == '\r')
					++at;
				if (at < m_pdf.size() && m_pdf[at] == '\n')
					++at;
				std::map<Text, Text> values = Values(dictionary);
				size_t end = at + NumberOf(values, "Length");
				if (end == at || end > m_pdf.size() || !StartsWith(m_pdf, SkipSpace(m_pdf, end), "endstream"))
					end = m_pdf.find("endstream", at);
				if (end == NONE)
					return m_pdf.size();
				if (values["Type"] == "/ObjStm" && values["Filter"] == "/FlateDecode" && !values.count("DecodeParms") && !m_trailer.count("Encrypt"))
				{
					m_inflated.push_back(m_inflate(m_pdf.substr(at, end - at)));
					ReadInflated(m_inflated.back(), NumberOf(values, "N"), NumberOf(values, "First"));
				}
				return end;
			}

			void ReadInflated(Text text, uint64_t count, uint64_t first)
			{
				size_t at = 0;
				for (uint64_t i = 0; i < count; ++i)
				{
					uint64_t number, offset;
					at = SkipSpace(text, at);
					if (!ReadNumber(text, at, number))
						return;
					at = SkipSpace(text, at);
					if (!ReadNumber(text, at, offset))
						return;
					size_t from = SkipSpace(text, first + offset), end = ValueEnd(text, from);
					if (end != NONE)
						m_objects[number] = { text.substr(from, end - from), 0 };
				}
			}

			// The page's text with its boxes in it, empty if they are already or it's not a page
			std::string PageWithBoxes(Text page)
			{
				if (!StartsWith(page, 0, "<<") || page.find("Box") == NONE)
					return "";
				std::map<Text, Text> values = Values(page);
				if (values["Type"] != "/Page")
					return "";
				std::string changed(page);
				for (Text name : { Text("MediaBox"), Text("CropBox") })
				{
					Text box = values[name];
					size_t at = 0;
					uint64_t number;
					if (box.empty() || !ReadReference(box, at, number))
						continue;
					auto found = m_objects.find(number);
					if (found == m_objects.end() || !IsBox(found->second.value))
						return "";
					// The names are the first ones: their values are searched from there
					size_t nameAt = changed.find("/" + std::string(name));
					size_t valueAt = nameAt == NONE ? NONE : changed.find(std::string(box), nameAt);
					if (valueAt == NONE)
						return "";
					changed.replace(valueAt, box.size(), " " + std::string(found->second.value));
				}
				return changed == page ? "" : changed;
			}

			// Four numbers
			static bool IsBox(Text box)
			{
				if (box.size() < 2 || box.front() != '[')
					return false;
				int count = 0;
				for (size_t at = SkipSpace(box, 1); at < box.size() && box[at] != ']'; ++count)
				{
					size_t end = at;
					while (end < box.size() && (IsDigit(box[end]) || Text("+-.").find(box[end]) != NONE))
						++end;
					if (end == at)
						return false;
					at = SkipSpace(box, end);
					if (at < box.size() && box[at] == 'R')
						return false;
				}
				return count == 4;
			}

			std::string Write(const std::map<uint64_t, std::string>& pages)
			{
				std::string update = "\n";
				// Number, generation, place
				std::vector<std::pair<uint64_t, std::pair<uint64_t, uint64_t>>> places;
				for (const auto& page : pages)
				{
					uint64_t generation = m_objects[page.first].generation;
					places.push_back({ page.first, { generation, m_pdf.size() + update.size() } });
					update += std::to_string(page.first) + " " + std::to_string(generation) + " obj\n" + page.second + "\nendobj\n";
				}
				uint64_t table = m_pdf.size() + update.size();
				std::string trailer = " /Prev " + std::to_string(m_lastTable);
				for (Text name : { Text("Root"), Text("Info"), Text("ID"), Text("Encrypt") })
					if (m_trailer.count(name))
						trailer += " /" + std::string(name) + " " + std::string(m_trailer[name]);
				if (m_isStream)
				{
					places.push_back({ m_size, { 0, table } });
					std::string index, data;
					for (const auto& place : places)
					{
						index += " " + std::to_string(place.first) + " 1";
						data += '\1';
						for (int shift = 56; shift >= 0; shift -= 8)
							data += (char)(place.second.second >> shift & 0xFF);
						data += (char)(place.second.first >> 8 & 0xFF);
						data += (char)(place.second.first & 0xFF);
					}
					update += std::to_string(m_size) + " 0 obj\n<< /Type /XRef /Size " + std::to_string(m_size + 1) + trailer
						+ " /W [1 8 2] /Index [" + index.substr(1) + "] /Length " + std::to_string(data.size()) + " >>\nstream\n" + data + "\nendstream\nendobj\n";
				}
				else
				{
					update += "xref\n";
					for (const auto& place : places)
					{
						std::string offset = std::to_string(place.second.second), generation = std::to_string(place.second.first);
						if (offset.size() > 10 || generation.size() > 5)
							return "";
						update += std::to_string(place.first) + " 1\n" + std::string(10 - offset.size(), '0') + offset + " "
							+ std::string(5 - generation.size(), '0') + generation + " n \n";
					}
					update += "trailer\n<< /Size " + std::to_string(m_size) + trailer + " >>\n";
				}
				return update + "startxref\n" + std::to_string(table) + "\n%%EOF\n";
			}

			Text m_pdf;
			const std::function<std::string(Text)>& m_inflate;
			std::unordered_map<uint64_t, Object> m_objects;
			// Their texts are in the objects: a list doesn't move them
			std::list<std::string> m_inflated;
			std::map<Text, Text> m_trailer;
			uint64_t m_lastTable = 0;
			uint64_t m_size = 0;
			bool m_isStream = false;
		};
	}

	std::string PageBoxesUpdate(std::string_view pdf, const std::function<std::string(std::string_view)>& inflate)
	{
		return File(pdf, inflate).Update();
	}
}
