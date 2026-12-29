#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

// Java's strings (UTF-16), the engine's (wchar_t has a whole letter, 32 bits) and UTF-8, one to another.
// JNI's own ("modified" UTF-8) has an emoji as two halves, for which the standard library's conversions
// throw; and what a file has may be no UTF-8 at all. Here halves without the other one and broken bytes
// become U+FFFD, and nothing throws.
namespace eo
{
	namespace strings
	{
		const uint32_t BROKEN = 0xFFFD;

		inline bool IsHigh(uint32_t unit) { return unit >= 0xD800 && unit <= 0xDBFF; }
		inline bool IsLow(uint32_t unit) { return unit >= 0xDC00 && unit <= 0xDFFF; }

		// Of UTF-16, or of whole letters, among which there may be halves too
		template <typename Unit, typename Add>
		void EachLetter(const Unit* units, size_t length, Add add)
		{
			for (size_t i = 0; i < length; ++i)
			{
				uint32_t code = static_cast<uint32_t>(units[i]);
				if (IsHigh(code) && i + 1 < length && IsLow(static_cast<uint32_t>(units[i + 1])))
					code = 0x10000 + ((code - 0xD800) << 10) + (static_cast<uint32_t>(units[++i]) - 0xDC00);
				else if (IsHigh(code) || IsLow(code) || code > 0x10FFFF)
					code = BROKEN;
				add(code);
			}
		}

		template <typename Add>
		void EachLetterOfUtf8(const std::string& text, Add add)
		{
			for (size_t i = 0; i < text.size();)
			{
				const unsigned char first = text[i++];
				const int more = first < 0x80 ? 0 : first < 0xC0 ? -1 : first < 0xE0 ? 1 : first < 0xF0 ? 2 : first < 0xF8 ? 3 : -1;
				uint32_t code = more <= 0 ? first : first & (0x3F >> more);
				bool whole = more >= 0 && i + more <= text.size();
				for (int k = 0; whole && k < more; ++k)
				{
					const unsigned char next = text[i + k];
					whole = (next & 0xC0) == 0x80;
					code = (code << 6) | (next & 0x3F);
				}
				// Longer than needed, halves of UTF-16 and past the last letter
				static const uint32_t least[] = { 0, 0x80, 0x800, 0x10000 };
				whole = whole && code >= least[more] && code <= 0x10FFFF && !IsHigh(code) && !IsLow(code);
				if (whole)
					i += more;
				add(whole ? code : BROKEN);
			}
		}
	}

	template <typename Unit>
	std::wstring WideFromUtf16(const Unit* units, size_t length)
	{
		static_assert(sizeof(Unit) == 2 && sizeof(wchar_t) == 4, "wchar_t has a whole letter");
		std::wstring result;
		result.reserve(length);
		strings::EachLetter(units, length, [&](uint32_t code) { result += static_cast<wchar_t>(code); });
		return result;
	}

	inline std::wstring WideFromUtf8(const std::string& text)
	{
		std::wstring result;
		result.reserve(text.size());
		strings::EachLetterOfUtf8(text, [&](uint32_t code) { result += static_cast<wchar_t>(code); });
		return result;
	}

	template <typename Unit>
	std::string Utf8FromUtf16(const Unit* units, size_t length)
	{
		std::string result;
		result.reserve(length);
		strings::EachLetter(units, length, [&](uint32_t code)
		{
			const auto tail = [&](int shift) { result += static_cast<char>(0x80 | ((code >> shift) & 0x3F)); };
			if (code < 0x80)
				result += static_cast<char>(code);
			else if (code < 0x800)
				result += static_cast<char>(0xC0 | (code >> 6)), tail(0);
			else if (code < 0x10000)
				result += static_cast<char>(0xE0 | (code >> 12)), tail(6), tail(0);
			else
				result += static_cast<char>(0xF0 | (code >> 18)), tail(12), tail(6), tail(0);
		});
		return result;
	}

	inline std::string Utf8FromWide(const std::wstring& text) { return Utf8FromUtf16(text.data(), text.size()); }

	inline std::u16string Utf16FromUtf8(const std::string& text)
	{
		std::u16string result;
		result.reserve(text.size());
		strings::EachLetterOfUtf8(text, [&](uint32_t code)
		{
			if (code >= 0x10000)
			{
				result += static_cast<char16_t>(0xD800 + ((code - 0x10000) >> 10));
				code = 0xDC00 + ((code - 0x10000) & 0x3FF);
			}
			result += static_cast<char16_t>(code);
		});
		return result;
	}
}
