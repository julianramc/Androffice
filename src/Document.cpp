#include "Document.h"
#include "DrawingDocument.h"
#include "JavaStrings.h"
#include "PdfBoxes.h"

#include "cells_js.h"
#include "markdown_js.h"
#include "pages_js.h"
#include "slides_js.h"
#include "tools_js.h"
#include "engine_js.h"
#include "html_js.h"
#include "pdf_js.h"

#include "Common/OfficeFileErrorDescription.h"
#include "Common/OfficeFileFormatDefines.h"
#include "Common/OfficeFileFormats.h"
#include "DesktopEditor/common/Base64.h"
#include "DesktopEditor/common/Directory.h"
#include "DesktopEditor/common/File.h"
#include "DesktopEditor/doctrenderer/docbuilder.h"
#include "DesktopEditor/doctrenderer/drawingfile.h"
#include "DesktopEditor/doctrenderer/embed/DrawingFileEmbed.h"
#include "DesktopEditor/doctrenderer/embed/GraphicsEmbed.h"
#include "DesktopEditor/graphics/pro/Fonts.h"
#include "DesktopEditor/graphics/pro/Image.h"
#include "DesktopEditor/raster/BgraFrame.h"
#include "OfficeUtils/src/OfficeUtils.h"
#include "PdfFile/PdfFile.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdlib>
#include <cstring>
#include <cwchar>
#include <cwctype>
#include <fcntl.h>
#include <fstream>
#include <functional>
#include <map>
#include <sstream>
#include <string>
#include <string_view>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

#ifdef __ANDROID__
#include <android/log.h>
#else
#include <iostream>
#include <sys/wait.h>
#endif

#ifdef __ANDROID__
// x2t built as a library (core's x2tlib, libx2t.so)
extern "C" int X2T_Convert(int argc, char* argv[]);
#endif

using NSDoctRenderer::CDocBuilder;
using NSDoctRenderer::CDocBuilderContext;
using NSDoctRenderer::CDocBuilderContextScope;
using NSDoctRenderer::CDocBuilderValue;

namespace eo
{
	namespace
	{
		// Durations of the steps of opening and saving: logcat (EditorEngine) or stderr
		class Timer
		{
		public:
			void Log(const char* step)
			{
				auto now = std::chrono::steady_clock::now();
				long long ms = std::chrono::duration_cast<std::chrono::milliseconds>(now - m_start).count();
				m_start = now;
#ifdef __ANDROID__
				__android_log_print(ANDROID_LOG_INFO, "EditorEngine", "%s: %lld ms", step, ms);
#else
				std::cerr << step << ": " << ms << " ms" << std::endl;
#endif
			}

		private:
			std::chrono::steady_clock::time_point m_start = std::chrono::steady_clock::now();
		};

		// Fonts shared by all tiles, so drawing a tile doesn't reload the font index
		NSFonts::IApplicationFonts* g_fonts = nullptr;
		std::wstring g_runtimeDir;

#ifdef __ANDROID__
		// docbuilder starts the x2t executable to convert; Android apps can't, so run x2t in-process
		int ConvertWithX2t(const wchar_t* paramsPath)
		{
			std::string path = Utf8FromWide(paramsPath);
			char program[] = "x2t";
			char* argv[] = { program, path.data() };
			return X2T_Convert(2, argv);
		}
#endif

		// Runs x2t with a task file, as docbuilder does
		int RunX2t(const std::wstring& paramsPath)
		{
#ifdef __ANDROID__
			return ConvertWithX2t(paramsPath.c_str());
#else
			std::string command = "\"" + Utf8FromWide(g_runtimeDir + L"/x2t") +
			                      "\" \"" + Utf8FromWide(paramsPath) + "\"";
			int status = std::system(command.c_str());
			return WIFEXITED(status) ? WEXITSTATUS(status) : -1;
#endif
		}

		// sdkjs' PDF editor reads PDFs through core's PDF reader (drawingfile_native.js), as in
		// x2t: the engine's reader of the file (pdf.js' CreateEmbedObject("CDrawingFileEmbed")).
		// core's readers share global settings that each one creates and deletes, so there is
		// only one, the engine's, which sdkjs doesn't own.
		IOfficeDrawingFile* g_pdfFile = nullptr;

		NSJSBase::CJSEmbedObject* CreateDrawingFileEmbed()
		{
			CDrawingFileEmbed* embed = new CDrawingFileEmbed();
			embed->m_pFile = new CDrawingFile(g_fonts);
			if (g_pdfFile)
				embed->m_pFile->SetInternalFile(g_pdfFile);
			return embed;
		}

		// A string as a JavaScript literal
		std::wstring JsString(const std::wstring& text)
		{
			std::wstring result = L"\"";
			for (wchar_t c : text)
			{
				if (c == L'\\' || c == L'"')
					result += L'\\';
				if (c < 0x20)
				{
					wchar_t escaped[8];
					swprintf(escaped, 8, L"\\u%04x", (unsigned)c);
					result += escaped;
					continue;
				}
				result += c;
			}
			return result + L"\"";
		}

		// Lets doctrenderer draw straight into the engine's pixel buffer
		class TileImage : public CGraphicsAppImage
		{
		public:
			TileImage(unsigned char* pixels, int width, int height, bool rgba, NSImages::IImageFilesCache* imageCache)
				: m_pixels(pixels), m_width(width), m_height(height)
			{
				SetFonts(g_fonts);
				SetImageCache(imageCache);
				SetRgba(rgba);
				// The pictures of presentation designs ("themeN/media/...", see PrepareThemes)
				SetThemesDirectory(g_runtimeDir + L"/sdkjs/slide/themes");
			}

			unsigned char* GetBits(int& width, int& height) override
			{
				width = m_width;
				height = m_height;
				return m_pixels;
			}

			unsigned char* AllocBits(const int&, const int&) override
			{
				return m_pixels;
			}

		private:
			unsigned char* m_pixels;
			int m_width;
			int m_height;
		};
	}

	struct Document::Private
	{
		std::unique_ptr<CDocBuilder> builder;
		std::unique_ptr<CDocBuilderContext> context;
		std::unique_ptr<CDocBuilderContextScope> scope;

		// The password of an encrypted file, to save it encrypted again
		std::wstring password;
		// A PDF form (ONLYOFFICE's, opened in the document editor) is saved as one again
		bool isPdfForm = false;
		// Plain text: how it was read, to write it the same way again
		TextOptions text;
		// Another PDF, in sdkjs' PDF editor (OpenPdf): sdkjs and the pages read a copy of the
		// file (the app replaces the file when saving), whose pages are drawn by core's reader
		bool isPdf = false;
		std::wstring pdfCopy;
		std::unique_ptr<DrawingDocument> pdfPages;
		// Readers opened since (see ReplacePdfReader)
		int pdfReaders = 0;

		// Pictures of pages without their text so far (WritePagePicture)
		int pagePictures = 0;

		// The fonts of the PDF among the engine's (AddFileFonts)
		std::vector<std::wstring> fileFonts;

		// Decoded images and metafiles, so tiles don't decode them again
		NSImages::IImageFilesCache* imageCache = nullptr;

		bool Run(const std::wstring& script, CDocBuilderValue* result = nullptr)
		{
			return builder && builder->ExecuteCommand(script.c_str(), result);
		}

		double RunNumber(const std::wstring& script)
		{
			CDocBuilderValue result;
			if (!Run(script, &result))
				return 0;
			return result.ToDouble();
		}

		// A list of whole numbers, given as text ("12 30")
		std::vector<int> RunNumbers(const std::wstring& script)
		{
			CDocBuilderValue result;
			std::vector<int> numbers;
			if (!Run(script, &result) || !result.IsString())
				return numbers;
			std::wistringstream text(std::wstring(result.ToString().c_str()));
			for (int number; text >> number;)
				numbers.push_back(number);
			return numbers;
		}
	};

	bool Document::Initialize(const std::wstring& runtimeDir)
	{
		Timer timer;
		CDocBuilder::Initialize(runtimeDir.c_str());
		g_runtimeDir = runtimeDir;
#ifdef __ANDROID__
		CDocBuilder::SetX2tConverter(&ConvertWithX2t);
#endif
		timer.Log("start V8");
		if (!g_fonts)
		{
			g_fonts = NSFonts::NSApplication::Create();
			g_fonts->InitializeFromFolder(runtimeDir + L"/fonts");
		}
		timer.Log("load the font index");
		NSJSBase::CJSContext::AddEmbedCreator("CDrawingFileEmbed", CreateDrawingFileEmbed, true);
		return true;
	}

	NSFonts::IApplicationFonts* Document::GetFonts()
	{
		return g_fonts;
	}

	void Document::Dispose()
	{
		RELEASEINTERFACE(g_fonts);
		CDocBuilder::Dispose();
	}

	Document::Document() : m_private(new Private())
	{
	}

	Document::~Document()
	{
		Close();
	}

	namespace
	{
		std::wstring XmlEscape(const std::wstring& text)
		{
			std::wstring result;
			for (wchar_t c : text)
			{
				switch (c)
				{
				case L'&': result += L"&amp;"; break;
				case L'<': result += L"&lt;"; break;
				case L'>': result += L"&gt;"; break;
				case L'"': result += L"&quot;"; break;
				// docbuilder turns ' in save parameters into quotes
				case L'\'': result += L"&apos;"; break;
				default: result += c;
				}
			}
			return result;
		}
	}

	// To an unencrypted file of the same format in tempDir (target)
	int Document::PrepareThemes()
	{
		// The designs' presentations, in the order of their names ("01_blank.pptx", ...)
		std::wstring dir = g_runtimeDir + L"/sdkjs/slide/themes";
		std::vector<std::wstring> sources;
		for (const std::wstring& file : NSDirectory::GetFiles(dir + L"/src"))
		{
			if (file.size() > 5 && file.compare(file.size() - 5, 5, L".pptx") == 0)
				sources.push_back(file);
		}
		std::sort(sources.begin(), sources.end());

		std::wstring names;
		int count = 0;
		for (const std::wstring& source : sources)
		{
			// As Document Server's allthemesgen: themeN/theme.bin and its pictures in themeN/media
			std::wstring out = dir + L"/theme" + std::to_wstring(count + 1);
			if (!NSFile::CFileBinary::Exists(out + L"/theme.bin"))
			{
				NSDirectory::CreateDirectory(out);
				std::wstring task = L"<?xml version=\"1.0\" encoding=\"utf-8\"?><TaskQueueDataConvert><m_sFileFrom>" + XmlEscape(source) +
					L"</m_sFileFrom><m_sFileTo>" + XmlEscape(out + L"/theme.bin") + L"</m_sFileTo><m_nFormatTo>" +
					std::to_wstring(AVS_OFFICESTUDIO_FILE_CANVAS) + L"</m_nFormatTo><m_bDontSaveAdditional>true</m_bDontSaveAdditional>" +
					L"<m_sFontDir>" + XmlEscape(g_runtimeDir + L"/fonts") + L"</m_sFontDir><m_sAllFontsPath>" +
					XmlEscape(g_runtimeDir + L"/fonts/AllFonts.js") + L"</m_sAllFontsPath></TaskQueueDataConvert>";
				std::wstring taskPath = out + L"/params.xml";
				NSFile::CFileBinary::SaveToFile(taskPath, task, true);
				int result = RunX2t(taskPath);
				NSFile::CFileBinary::Remove(taskPath);
				if (result != 0 || !NSFile::CFileBinary::Exists(out + L"/theme.bin"))
				{
					NSDirectory::DeleteDirectory(out);
					continue;
				}
			}
			std::wstring name = NSFile::GetFileName(source);
			name = name.substr(0, name.size() - 5);
			names += (count ? L"," : L"") + std::wstring(L"\"") + name + L"\"";
			++count;
		}
		Execute(L"eoEngine.setThemes([" + names + L"])");
		return count;
	}

	int Document::Decrypt(const std::wstring& path, const std::wstring& tempDir, const std::wstring& password, std::wstring& target)
	{
		std::wstring extension = path.substr(path.find_last_of(L'.') + 1);
		std::transform(extension.begin(), extension.end(), extension.begin(), ::towlower);
		// Old binary formats are decrypted to their modern ones
		static const std::map<std::wstring, std::pair<std::wstring, int>> formats = {
			{ L"doc", { L"docx", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCX } },
			{ L"docx", { L"docx", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCX } },
			{ L"docm", { L"docm", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCM } },
			{ L"dotx", { L"dotx", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOTX } },
			{ L"xls", { L"xlsx", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLSX } },
			{ L"xlsx", { L"xlsx", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLSX } },
			{ L"xlsm", { L"xlsm", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLSM } },
			{ L"xltx", { L"xltx", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLTX } },
			{ L"ppt", { L"pptx", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPTX } },
			{ L"pptx", { L"pptx", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPTX } },
			{ L"pptm", { L"pptm", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPTM } },
			{ L"ppsx", { L"ppsx", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPSX } },
			{ L"odt", { L"odt", AVS_OFFICESTUDIO_FILE_DOCUMENT_ODT } },
			{ L"ods", { L"ods", AVS_OFFICESTUDIO_FILE_SPREADSHEET_ODS } },
			{ L"odp", { L"odp", AVS_OFFICESTUDIO_FILE_PRESENTATION_ODP } }
		};
		auto format = formats.find(extension);
		if (format == formats.end())
			return -1;
		target = tempDir + L"/decrypted." + format->second.first;
		std::wstring task = L"<?xml version=\"1.0\" encoding=\"utf-8\"?><TaskQueueDataConvert><m_sFileFrom>" + XmlEscape(path) +
			L"</m_sFileFrom><m_sFileTo>" + XmlEscape(target) + L"</m_sFileTo><m_nFormatTo>" + std::to_wstring(format->second.second) +
			L"</m_nFormatTo><m_sPassword>" + XmlEscape(password) + L"</m_sPassword><m_sFontDir>" + XmlEscape(g_runtimeDir + L"/fonts") +
			L"</m_sFontDir><m_sAllFontsPath>" + XmlEscape(g_runtimeDir + L"/fonts/AllFonts.js") +
			L"</m_sAllFontsPath><m_bIsNoBase64>true</m_bIsNoBase64><m_sTempDir>" + XmlEscape(tempDir) +
			L"</m_sTempDir></TaskQueueDataConvert>";
		// Before docbuilder, which creates it
		NSDirectory::CreateDirectories(tempDir);
		std::wstring taskPath = tempDir + L"/decrypt.xml";
		NSFile::CFileBinary::SaveToFile(taskPath, task, true);
		int result = RunX2t(taskPath);
		NSFile::CFileBinary::Remove(taskPath);
		return result;
	}

	static bool IsEmptyFile(const std::wstring& path)
	{
		NSFile::CFileBinary file;
		if (!file.OpenFile(path))
			return false;
		bool empty = file.GetFileSize() == 0;
		file.CloseFile();
		return empty;
	}

	// A PDF that isn't one of the document editor's forms: those have their document in the first
	// object, as core's COfficeFileFormatChecker::isPdfOformFormatFile looks for it
	static bool IsPlainPdf(const std::wstring& path)
	{
		NSFile::CFileBinary file;
		if (!file.OpenFile(path))
			return false;
		BYTE start[4096];
		DWORD size = 0;
		file.ReadFile(start, sizeof(start), size);
		file.CloseFile();
		std::string text(reinterpret_cast<const char*>(start), size);
		return text.find("%PDF-") != std::string::npos && text.find("ONLYOFFICEFORM") == std::string::npos;
	}

	// x2t's options for plain text, which it can't open without (AVS_FILEUTILS_ERROR_CONVERT_NEED_PARAMS)
	static std::wstring TextParams(const TextOptions& text)
	{
		std::wstring params;
		if (text.encoding >= 0)
			params += L"<m_nCsvTxtEncoding>" + std::to_wstring(text.encoding) + L"</m_nCsvTxtEncoding>";
		if (text.delimiter >= 0)
			params += L"<m_nCsvDelimiter>" + std::to_wstring(text.delimiter) + L"</m_nCsvDelimiter>";
		return params;
	}

	int Document::Open(const std::wstring& path, const std::wstring& tempDir, const std::wstring& password,
	                   const TextOptions& text, const std::wstring& language)
	{
		Close();

		m_private->imageCache = NSImages::NSFilesCache::Create(g_fonts);
		m_private->builder.reset(new CDocBuilder());
		m_private->builder->SetTmpFolder(tempDir.c_str());
		// sdkjs' native calls get no temporary directory and take the process's (on Android none
		// to write to, and core terminates on a picture it can't write there); for PDFs, core's
		// readers share where they put the file's embedded fonts, so the pages would lose them too
		NSDirectory::CreateDirectories(tempDir);
		NSFile::CFileBinary::SetTempPath(tempDir);
		Timer timer;
		// An encrypted file is decrypted first: docbuilder takes the kind of document from the
		// file it opens, which for an encrypted one is an encrypted container
		std::wstring openPath = path;
		if (!password.empty())
		{
			int decrypted = Decrypt(path, tempDir, password, openPath);
			if (decrypted != 0)
			{
				Close();
				return decrypted;
			}
		}
		std::wstring extension = path.substr(path.find_last_of(L'.') + 1);
		std::transform(extension.begin(), extension.end(), extension.begin(), ::towlower);
		// An empty text file: x2t converts none, so a copy with one empty line
		if ((TextFile::IsTextFormat(extension) || extension == L"md") && IsEmptyFile(openPath))
		{
			std::wstring blank = tempDir + L"/empty." + extension;
			NSDirectory::CreateDirectories(tempDir);
			NSFile::CFileBinary file;
			if (file.CreateFileW(blank))
			{
				BYTE line = '\n';
				file.WriteFile(&line, 1);
				file.CloseFile();
				openPath = blank;
			}
		}
		if (TextFile::IsTextFormat(extension))
			m_private->text = TextFile::Guess(openPath, extension, language, text);
		// Other PDFs than forms of the document editor: sdkjs' PDF editor. Not found out by
		// converting them, as docbuilder would: x2t reads all their pages for it, which takes
		// minutes for some, and can't in the end
		bool isPlainPdf = extension == L"pdf" && IsPlainPdf(openPath);
		int converted = isPlainPdf ? -1 : m_private->builder->OpenFile(openPath.c_str(), TextParams(m_private->text).c_str());
		if (openPath != path)
			NSFile::CFileBinary::Remove(openPath);
		if (converted != 0 && extension == L"pdf")
			return OpenPdf(path, tempDir, password);
		if (converted != 0)
		{
			Close();
			return converted;
		}
		m_private->password = password;
		m_private->isPdfForm = extension == L"pdf";
		timer.Log("convert (x2t)");

		// The first command creates the V8 context and loads sdkjs with the document.
		// It then stays entered, so results of later commands can be read.
		if (!m_private->Run(L"void 'load sdkjs';"))
		{
			Close();
			return -1;
		}
		timer.Log("load sdkjs and the document");
		m_private->context.reset(new CDocBuilderContext(m_private->builder->GetContext()));
		m_private->scope.reset(new CDocBuilderContextScope(m_private->context->CreateScope()));

		std::wstring engineJs = WideFromUtf8(kEngineJs);
		std::wstring htmlJs = WideFromUtf8(kHtmlJs);
		std::wstring cellsJs = WideFromUtf8(kCellsJs);
		std::wstring pagesJs = WideFromUtf8(kPagesJs);
		std::wstring markdownJs = WideFromUtf8(kMarkdownJs);
		std::wstring slidesJs = WideFromUtf8(kSlidesJs);
		std::wstring toolsJs = WideFromUtf8(kToolsJs);
		if (!m_private->Run(htmlJs) || !m_private->Run(cellsJs) || !m_private->Run(pagesJs) ||
			!m_private->Run(markdownJs) || !m_private->Run(slidesJs) || !m_private->Run(toolsJs) ||
			!m_private->Run(engineJs))
		{
			Close();
			return -1;
		}
		timer.Log("layout (engine.js)");
		// For the apps (a choice of others) and the tests
		if (m_private->text.encoding >= 0)
			m_private->Run(L"eoEngine.textOptions = {encoding: " + std::to_wstring(m_private->text.encoding) +
				L", delimiter: " + std::to_wstring(m_private->text.delimiter) + L"};");
		return 0;
	}

	// sdkjs' PDF editor (pdf.js) on core's PDF reader. Its scripts are part of the document
	// editor's, so docbuilder opens a blank document for the context first.
	// Adds to the engine's copy of a PDF what core's writer needs to be in its pages (PdfBoxes.h)
	static void WritePageBoxes(const std::wstring& path)
	{
		std::string name = Utf8FromWide(path), update;
		int file = open(name.c_str(), O_RDONLY);
		struct stat info;
		if (file < 0)
			return;
		if (fstat(file, &info) == 0 && info.st_size > 0)
		{
			void* data = mmap(nullptr, (size_t)info.st_size, PROT_READ, MAP_PRIVATE, file, 0);
			if (data != MAP_FAILED)
			{
				update = PageBoxesUpdate(std::string_view((const char*)data, (size_t)info.st_size), [](std::string_view deflated)
				{
					COfficeUtils zip;
					std::string text;
					// Its size isn't known: up to a thousand times, the most deflate does
					for (size_t size = deflated.size() * 8 + 1024; size <= deflated.size() * 1032 + 65536; size *= 4)
					{
						text.resize(size);
						ULONG length = (ULONG)size;
						if (zip.Uncompress((BYTE*)&text[0], &length, (BYTE*)deflated.data(), (ULONG)deflated.size()) == S_OK)
							return text.substr(0, length);
					}
					return std::string();
				});
				munmap(data, (size_t)info.st_size);
			}
		}
		close(file);
		if (update.empty())
			return;
		std::ofstream copy(name, std::ios::binary | std::ios::app);
		copy.write(update.data(), (std::streamsize)update.size());
		copy.close();
		// All of it or nothing
		if (!copy && truncate(name.c_str(), info.st_size) != 0)
			NSFile::CFileBinary::Remove(path);
	}

	int Document::OpenPdf(const std::wstring& path, const std::wstring& tempDir, const std::wstring& password)
	{
		Timer timer;
		m_private->builder->CloseFile();
		m_private->pdfCopy = tempDir + L"/original.pdf";
		m_private->pdfPages.reset(new DrawingDocument());
		bool copied = NSFile::CFileBinary::Copy(path, m_private->pdfCopy);
		if (copied)
			WritePageBoxes(m_private->pdfCopy);
		DrawingDocument::OpenResult opened = copied
			? m_private->pdfPages->Open(m_private->pdfCopy, password, tempDir) : DrawingDocument::Failed;
		if (opened != DrawingDocument::Opened)
		{
			Close();
			return opened == DrawingDocument::NeedsPassword ? ERROR_PASSWORD : -1;
		}
		if (m_private->builder->OpenFile((g_runtimeDir + L"/empty/new.docx").c_str(), L"") != 0 ||
		    !m_private->Run(L"void 'load sdkjs';"))
		{
			Close();
			return -1;
		}
		timer.Log("load sdkjs");
		m_private->context.reset(new CDocBuilderContext(m_private->builder->GetContext()));
		m_private->scope.reset(new CDocBuilderContextScope(m_private->context->CreateScope()));
		m_private->isPdf = true;

		std::string reader;
		if (!NSFile::CFileBinary::ReadAllTextUtf8A(g_runtimeDir + L"/sdkjs/pdf/src/engine/drawingfile_native.js", reader) ||
		    !m_private->Run(WideFromUtf8(reader)) ||
		    !m_private->Run(L"window.eoPdfFile = { path: " + JsString(m_private->pdfCopy) + L", password: " + JsString(password) + L" };"))
		{
			Close();
			return -1;
		}
		std::wstring engineJs = WideFromUtf8(kEngineJs);
		std::wstring pdfJs = WideFromUtf8(kPdfJs);
		g_pdfFile = m_private->pdfPages->File();
		std::wstring htmlJs = WideFromUtf8(kHtmlJs);
		bool started = m_private->Run(htmlJs) && m_private->Run(engineJs) && m_private->Run(pdfJs);
		g_pdfFile = nullptr;
		if (!started || m_private->RunNumber(L"window.eoPdfError || 0") != 0)
		{
			Close();
			return -1;
		}
		m_private->password = password;
		timer.Log("open the PDF (pdf.js)");
		return 0;
	}

	void Document::Close()
	{
		m_private->isPdf = false;
		m_private->text = TextOptions();
		m_private->scope.reset();
		m_private->context.reset();
		if (m_private->builder)
			m_private->builder->CloseFile();
		m_private->builder.reset();
		RemoveFileFonts();
		// After sdkjs, which reads it
		m_private->pdfPages.reset();
		RELEASEINTERFACE(m_private->imageCache);
	}

	int Document::Save(const std::wstring& path, const std::wstring& extension)
	{
		if (m_private->isPdf)
			return extension == L"pdf" ? SavePdf(path) : -1;
		// PDF and other exports aren't encrypted with the document's password
		bool keepsPassword = extension != L"pdf" && extension != L"txt" && extension != L"csv" && extension != L"html" && extension != L"md";
		return SaveWithPassword(path, extension, keepsPassword ? m_private->password : L"");
	}

	void Document::SetPassword(const std::wstring& password)
	{
		m_private->password = password;
		m_private->Run(L"eoEngine.passwordChanged = true;");
	}

	int Document::SaveWithPassword(const std::wstring& path, const std::wstring& extension, const std::wstring& password)
	{
		// docbuilder's own extension list is short and falls back to docx
		static const std::map<std::wstring, int> formats = {
			{ L"docx", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCX },
			{ L"docm", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCM },
			{ L"dotx", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOTX },
			{ L"dotm", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOTM },
			{ L"docxf", AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCXF },
			{ L"oform", AVS_OFFICESTUDIO_FILE_DOCUMENT_OFORM },
			{ L"odt", AVS_OFFICESTUDIO_FILE_DOCUMENT_ODT },
			{ L"ott", AVS_OFFICESTUDIO_FILE_DOCUMENT_OTT },
			{ L"rtf", AVS_OFFICESTUDIO_FILE_DOCUMENT_RTF },
			{ L"txt", AVS_OFFICESTUDIO_FILE_DOCUMENT_TXT },
			{ L"html", AVS_OFFICESTUDIO_FILE_DOCUMENT_HTML },
			{ L"epub", AVS_OFFICESTUDIO_FILE_DOCUMENT_EPUB },
			{ L"fb2", AVS_OFFICESTUDIO_FILE_DOCUMENT_FB2 },
			{ L"md", AVS_OFFICESTUDIO_FILE_DOCUMENT_MD },
			{ L"pptx", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPTX },
			{ L"pptm", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPTM },
			{ L"ppsx", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPSX },
			{ L"ppsm", AVS_OFFICESTUDIO_FILE_PRESENTATION_PPSM },
			{ L"potx", AVS_OFFICESTUDIO_FILE_PRESENTATION_POTX },
			{ L"potm", AVS_OFFICESTUDIO_FILE_PRESENTATION_POTM },
			{ L"odp", AVS_OFFICESTUDIO_FILE_PRESENTATION_ODP },
			{ L"otp", AVS_OFFICESTUDIO_FILE_PRESENTATION_OTP },
			{ L"xlsx", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLSX },
			{ L"xlsm", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLSM },
			{ L"xltx", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLTX },
			{ L"xltm", AVS_OFFICESTUDIO_FILE_SPREADSHEET_XLTM },
			{ L"ods", AVS_OFFICESTUDIO_FILE_SPREADSHEET_ODS },
			{ L"ots", AVS_OFFICESTUDIO_FILE_SPREADSHEET_OTS },
			{ L"csv", AVS_OFFICESTUDIO_FILE_SPREADSHEET_CSV },
			{ L"pdf", AVS_OFFICESTUDIO_FILE_CROSSPLATFORM_PDF }
		};
		std::wstring key = extension;
		std::transform(key.begin(), key.end(), key.begin(), ::towlower);
		auto format = formats.find(key);
		if (!m_private->builder || format == formats.end())
			return -1;
		if (key == L"pdf")
			return ExportPdf(path, password);
		if (key == L"md")
			return ExportMarkdown(path);
		int formatType = format->second;
		m_private->Run(L"eoEngine.beforeSave();");
		std::wstring params = password.empty() ? L"" : L"<m_sSavePassword>" + XmlEscape(password) + L"</m_sSavePassword>";
		// A csv saved as csv keeps its encoding and delimiter. x2t writes txt in UTF-8 (with a byte
		// order mark) whatever its encoding, other csv in UTF-8 with commas.
		if (key == L"csv" && m_private->text.delimiter >= 0)
			params += TextParams(m_private->text);
		int error = m_private->builder->SaveFile(formatType, path.c_str(), params.empty() ? nullptr : params.c_str());
		m_private->Run(std::wstring(L"eoEngine.afterSave(") + (error == 0 ? L"true" : L"false") + L");");
		return error;
	}

	// x2t would write it from HTML, which it can't make on Android (see ExportPdf)
	int Document::ExportMarkdown(const std::wstring& path)
	{
		// Begins with a line break of its own: nothing at all is a failure, which must not empty the file
		std::string text = Execute(L"eoEngine.toMarkdown ? eoEngine.toMarkdown() : ''");
		NSFile::CFileBinary file;
		if (text.empty() || !file.CreateFileW(path))
			return -1;
		bool written = text.size() == 1 || file.WriteFile((const BYTE*)text.data() + 1, (DWORD)(text.size() - 1));
		file.CloseFile();
		return written ? 0 : -1;
	}

	// PDFs of documents, spreadsheets and presentations, as x2t writes them: sdkjs draws the pages
	// into drawing commands (eoEngine.pdfCommands), core's PDF writer turns them into the file. Not
	// through x2t: its renderer reads DoctRenderer.config from the program's directory, which on
	// Android is the system's (so it runs without sdkjs and fails). A PDF form carries the
	// document (docx) to edit it again, as x2t's doct_bin2pdfoform.
	int Document::ExportPdf(const std::wstring& path, const std::wstring& password)
	{
		Timer timer;
		m_private->Run(L"eoEngine.beforeSave();");
		// Next to docbuilder's file (Editor.bin), whose pictures are in media/
		std::wstring imagesDir = WideFromUtf8(Execute(L"eoEngine.getImagesDirectory()"));
		std::wstring fileDir = NSFile::GetDirectoryName(imagesDir);
		std::wstring commandsPath = fileDir + L"/pdf.bin";
		std::wstring metaPath = fileDir + L"/meta.docx";
		int error = -1;
		if (!m_private->isPdfForm || m_private->builder->SaveFile(AVS_OFFICESTUDIO_FILE_DOCUMENT_DOCX, metaPath.c_str()) == 0)
		{
			JSSmart<NSJSBase::CJSContext> context = NSJSBase::CJSContext::GetCurrent();
			JSSmart<NSJSBase::CJSTryCatch> tryCatch = context->GetExceptions();
			JSSmart<NSJSBase::CJSValue> result = context->runScript("eoEngine.pdfCommands()", tryCatch);
			NSFile::CFileBinary file;
			if (!tryCatch->Check() && result->isTypedArray() && file.CreateFileW(commandsPath))
			{
				JSSmart<NSJSBase::CJSTypedArray> array = result->toTypedArray();
				NSJSBase::CJSDataBuffer commands = array->getData();
				file.WriteFile(commands.Data, (DWORD)std::min<size_t>((size_t)array->getCount(), commands.Len));
				file.CloseFile();
				timer.Log("pdf: sdkjs' pages");

				CPdfFile pdf(g_fonts);
				pdf.CreatePdf();
				pdf.SetTempDirectory(fileDir);
				if (!password.empty())
					pdf.SetPassword(password);
				if (m_private->isPdfForm)
				{
					BYTE* meta = nullptr;
					DWORD metaLength = 0;
					if (NSFile::CFileBinary::ReadAllBytes(metaPath, &meta, metaLength))
						pdf.AddMetaData(NSFile::CUtf8Converter::GetUnicodeFromCharPtr(g_format_oform_pdf_meta_tag, (LONG)strlen(g_format_oform_pdf_meta_tag)), meta, metaLength);
					RELEASEARRAYOBJECTS(meta);
				}
				CConvertFromBinParams params;
				params.m_sMediaDirectory = fileDir;
				params.m_sThemesDirectory = g_runtimeDir + L"/sdkjs/slide/themes";
				error = pdf.OnlineWordToPdfFromBinary(commandsPath, path, &params) == S_OK ? 0 : AVS_FILEUTILS_ERROR_CONVERT;
				timer.Log("pdf: write");
			}
		}
		NSFile::CFileBinary::Remove(commandsPath);
		NSFile::CFileBinary::Remove(metaPath);
		m_private->Run(std::wstring(L"eoEngine.afterSave(") + (error == 0 ? L"true" : L"false") + L");");
		return error;
	}

	// sdkjs' changes (eoEngine.savePdf: CHtmlPage.Save's edit commands) applied to a copy of the
	// file, as x2t applies them
	int Document::SavePdf(const std::wstring& path)
	{
		Timer timer;
		m_private->Run(L"eoEngine.beforeSave();");
		JSSmart<NSJSBase::CJSContext> context = NSJSBase::CJSContext::GetCurrent();
		JSSmart<NSJSBase::CJSTryCatch> tryCatch = context->GetExceptions();
		JSSmart<NSJSBase::CJSValue> result = context->runScript("eoEngine.savePdf()", tryCatch);
		int error = -1;
		if (!tryCatch->Check() && result->isTypedArray())
		{
			JSSmart<NSJSBase::CJSTypedArray> array = result->toTypedArray();
			NSJSBase::CJSDataBuffer commands = array->getData();
			// The array's own length: its buffer may be larger, and zeros after the commands
			// would make core read empty commands without end
			size_t length = std::min<size_t>((size_t)array->getCount(), commands.Len);
			timer.Log("save: sdkjs' changes");
			// After the "%PDF" signature
			if (length >= 4 && m_private->pdfPages)
			{
				// Pictures by their names in the images directory: core looks for them in
				// <media dir>/media, the images directory being docbuilder's <file dir>/media
				std::wstring imagesDir = WideFromUtf8(Execute(L"eoEngine.getImagesDirectory()"));
				std::wstring mediaDir = NSFile::GetDirectoryName(imagesDir);
				// With the engine's reader (one at a time, see g_pdfFile), which is closed then:
				// the file is opened again for sdkjs and the pages
				error = m_private->pdfPages->SaveWithEditCommands(path, commands.Data + 4, (unsigned int)(length - 4), mediaDir);
				if (!ReplacePdfReader(m_private->pdfCopy) && error == 0)
					error = -1;
				timer.Log("save: write the PDF");
			}
			if (commands.IsExternalize)
				commands.Free();
		}
		m_private->Run(std::wstring(L"eoEngine.afterSave(") + (error == 0 ? L"true" : L"false") + L");");
		return error;
	}

	std::string Document::Execute(const std::wstring& script)
	{
		CDocBuilderValue result;
		bool done = m_private->Run(script, &result);
		std::string text = done && result.IsString()
			? Utf8FromWide(result.ToString().c_str()) : std::string();
		// What the scripts ask of the engine after a command
		int requests = (int)m_private->RunNumber(L"(window.eoPdfReopen ? 1 : 0) + (window.eoImages ? 2 : 0) + (window.eoFileFonts ? 4 : 0) + (window.eoPagePicture ? 8 : 0)");
		if (requests & 2)
			WriteImages();
		if (requests & 4)
			AddFileFonts();
		if (requests & 8)
			WritePagePicture();
		if (m_private->isPdf && (requests & 1))
			ReopenPdf();
		return text;
	}

	// Pictures sdkjs has as data URLs (pdf.js' sendImgUrls: of pages made editable; textures and
	// patterns), written to the images directory under the names engine.js' imageFile gave them
	void Document::WriteImages()
	{
		CDocBuilderValue imagesDir;
		if (!m_private->Run(L"eoEngine.getImagesDirectory()", &imagesDir) || !imagesDir.IsString())
			return;
		std::wstring dir = imagesDir.ToString().c_str();
		for (;;)
		{
			CDocBuilderValue image;
			if (!m_private->Run(L"eoEngine.takeImage()", &image) || !image.IsString())
				return;
			// The name, then the picture in base64
			std::wstring text = image.ToString().c_str();
			size_t separator = text.find(L'\n');
			if (separator == std::wstring::npos)
				return;
			std::string base64(text.begin() + separator + 1, text.end());
			int length = NSBase64::Base64DecodeGetRequiredLength((int)base64.size());
			std::vector<BYTE> data(length);
			NSFile::CFileBinary file;
			if (NSBase64::Base64Decode(base64.c_str(), (int)base64.size(), data.data(), &length) &&
			    file.CreateFileW(dir + L"/" + text.substr(0, separator)))
			{
				file.WriteFile(data.data(), (DWORD)length);
				file.CloseFile();
			}
		}
	}

	// How long to draw a page's picture, about
	static const double MAX_PICTURE_MS = 8000;

	// What is behind the text of a page of the PDF, for pdf.js' editPageOverPicture: a picture in the
	// images directory, sharp enough to be printed
	void Document::WritePagePicture()
	{
		int page = (int)m_private->RunNumber(L"eoEngine.takePagePicture()");
		std::wstring dir = WideFromUtf8(Execute(L"eoEngine.getImagesDirectory()"));
		std::wstring name = L"page-" + std::to_wstring(++m_private->pagePictures) + L".png";
		PageSize size = m_private->pdfPages && page >= 0 ? m_private->pdfPages->GetPageSize(page) : PageSize();
		int width = 0, height = 0;
		std::vector<unsigned char> pixels;
		// Draws it at so many pixels a mm; tells how many milliseconds it took, less than 0 if it can't
		auto draw = [&](double scale) -> double
		{
			auto start = std::chrono::steady_clock::now();
			width = std::max(1, (int)(size.widthMm * scale));
			height = std::max(1, (int)(size.heightMm * scale));
			pixels.assign((size_t)width * height * 4, 0);
			if (!m_private->pdfPages->RenderTile(page, width, height, 0, 0, width, height, pixels.data(), false, false, false))
				return -1;
			return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - start).count();
		};
		if (size.widthMm > 0 && size.heightMm > 0 && !dir.empty())
		{
			// 200 dots an inch, fewer for a poster. A page of hundreds of parts seen through masks would
			// take minutes: a small one first tells how large it can be, down to 100 dots
			double scale = std::min(200 / 25.4, 3200 / std::max(size.widthMm, size.heightMm)), small = scale / 4;
			double took = draw(small);
			if (took * 16 > MAX_PICTURE_MS)
				scale = std::max(scale / 2, small * std::sqrt(MAX_PICTURE_MS / took));
			bool drawn = took >= 0 && took * 4 <= 2 * MAX_PICTURE_MS && draw(scale) >= 0;
			CBgraFrame frame;
			frame.put_Data(pixels.data());
			frame.put_Width(width);
			frame.put_Height(height);
			frame.put_Stride(4 * width);
			if (!drawn || !frame.SaveFile(dir + L"/" + name, 4 /* PNG */))
				width = 0;
			// The pixels are the vector's
			frame.put_Data(nullptr);
		}
		m_private->Run(L"eoEngine.pagePictureWritten(" + JsString(width > 0 ? name : L"") + L", " + std::to_wstring(width) + L", " + std::to_wstring(height) + L");");
	}

	// The PDF's own fonts that pages made editable are drawn with (pdf.js' takeFileFont): the graphics
	// find fonts by name, so each becomes one more of the list, under a name nothing else has: with
	// its own ("Calibri ..."), documents' Calibri would be drawn with the few letters of the PDF's
	void Document::AddFileFonts()
	{
		static int count = 0;
		CPdfFile* file = m_private->pdfPages ? dynamic_cast<CPdfFile*>(m_private->pdfPages->File()) : nullptr;
		for (;;)
		{
			CDocBuilderValue font;
			if (!m_private->Run(L"eoEngine.takeFileFont()", &font) || !font.IsString())
				return;
			std::wstring name = font.ToString().c_str();
			if (name.empty())
				return;
			// A copy: the reader that extracted it is replaced as the document is saved, and the
			// graphics keep fonts by their paths
			std::wstring number = std::to_wstring(++count);
			std::wstring path = NSFile::GetDirectoryName(m_private->pdfCopy) + L"/filefont" + number;
			std::wstring drawn = L"~filefont~" + number;
			std::wstring source = file ? file->GetEmbeddedFontPath(name) : std::wstring();
			if (!source.empty() && NSFile::CFileBinary::Copy(source, path))
			{
				g_fonts->GetList()->GetFonts()->push_back(new NSFonts::CFontInfo(drawn, L"Regular", path, 0, FALSE, FALSE, FALSE, nullptr,
					0, 0, 0, 0, 0, 0, 400, 5, 0, NSFonts::fontUnknown, 0, 0, 0, 0, 0, 0, 0));
				m_private->fileFonts.push_back(drawn);
			}
			m_private->Run(L"eoEngine.fileFontAdded(" + JsString(drawn) + L");");
		}
	}

	void Document::RemoveFileFonts()
	{
		if (g_fonts && !m_private->fileFonts.empty())
		{
			std::vector<NSFonts::CFontInfo*>* fonts = g_fonts->GetList()->GetFonts();
			for (size_t i = fonts->size(); i-- > 0;)
			{
				NSFonts::CFontInfo* info = (*fonts)[i];
				if (std::find(m_private->fileFonts.begin(), m_private->fileFonts.end(), info->m_wsFontName) == m_private->fileFonts.end())
					continue;
				fonts->erase(fonts->begin() + i);
				delete info;
			}
		}
		m_private->fileFonts.clear();
	}

	// Co-editing opens the server's file (pdf.js asks for it, eoPdfReopen): the engine's reader
	// of the old one goes first (core's readers share global settings, which each one deletes),
	// then sdkjs opens the new one (eoEngine.pdfReopened)
	void Document::ReopenPdf()
	{
		CDocBuilderValue request;
		if (!m_private->Run(L"window.eoPdfReopen || ''", &request) || !request.IsString())
			return;
		std::wstring path = request.ToString().c_str();
		if (path.empty())
			return;
		m_private->Run(L"window.eoPdfReopen = null;");
		bool opened = ReplacePdfReader(path);
		m_private->Run(L"eoEngine.pdfReopened(" + (opened ? JsString(path) : std::wstring(L"null")) + L");");
	}

	// The engine's reader on path, also for sdkjs (CDrawingFileEmbed): the old one goes first
	bool Document::ReplacePdfReader(const std::wstring& path)
	{
		m_private->pdfPages.reset();
		// A temporary directory of its own: core keeps the fonts it extracted there by their
		// paths, and the new reader would write other ones to the same paths
		std::wstring tempDir = NSFile::GetDirectoryName(m_private->pdfCopy) + L"/reader" + std::to_wstring(++m_private->pdfReaders);
		NSDirectory::CreateDirectory(tempDir);
		std::unique_ptr<DrawingDocument> pages(new DrawingDocument());
		if (pages->Open(path, m_private->password, tempDir) != DrawingDocument::Opened)
			return false;
		m_private->pdfPages = std::move(pages);
		JSSmart<NSJSBase::CJSValue> embed = NSJSBase::CJSContext::GetCurrent()->GetGlobal()->get("g_native_drawing_file");
		CDrawingFileEmbed* drawingFile = embed->isObject() ? dynamic_cast<CDrawingFileEmbed*>(embed->toObject()->getNative()) : nullptr;
		if (drawingFile && drawingFile->m_pFile)
			drawingFile->m_pFile->SetInternalFile(m_private->pdfPages->File());
		return true;
	}

	int Document::GetPageCount()
	{
		return (int)m_private->RunNumber(L"eoEngine.getPageCount()");
	}

	PageSize Document::GetPageSize(int page)
	{
		PageSize size;
		size.widthMm = m_private->RunNumber(L"eoEngine.getPageWidth(" + std::to_wstring(page) + L")");
		size.heightMm = m_private->RunNumber(L"eoEngine.getPageHeight(" + std::to_wstring(page) + L")");
		return size;
	}

	// Attaches the pixel buffer to the graphics object sdkjs will draw into (eoEngine.tile, after
	// beginTile; the document's context stays entered, see Open)
	bool Document::AttachTile(unsigned char* pixels, int width, int height, bool rgba)
	{
		JSSmart<NSJSBase::CJSContext> context = NSJSBase::CJSContext::GetCurrent();
		JSSmart<NSJSBase::CJSValue> native = context->GetGlobal()->get("eoEngine")->toObject()
			->get("tile")->toObject()->get("Native");
		CGraphicsEmbed* graphics = native->isObject()
			? dynamic_cast<CGraphicsEmbed*>(native->toObject()->getNative())
			: nullptr;
		if (!graphics)
			return false;
		graphics->SetAppImage(new TileImage(pixels, width, height, rgba, m_private->imageCache));
		return true;
	}

	// Draws the area (x, y, width, height) of a page of pageWidth x pageHeight pixels turned
	// clockwise by rotation (0, 90, 180, 270): draw draws the unrotated page's part under it
	static bool DrawTurned(int rotation, int pageWidth, int pageHeight, int x, int y, int width, int height,
	                       unsigned char* pixels, const std::function<bool(int, int, int, int, int, int, unsigned char*)>& draw)
	{
		if (rotation != 90 && rotation != 180 && rotation != 270)
			return draw(pageWidth, pageHeight, x, y, width, height, pixels);

		int unrotatedWidth = rotation == 180 ? pageWidth : pageHeight;
		int unrotatedHeight = rotation == 180 ? pageHeight : pageWidth;
		int ux = rotation == 90 ? y : rotation == 180 ? unrotatedWidth - x - width : unrotatedWidth - y - height;
		int uy = rotation == 90 ? unrotatedHeight - x - width : rotation == 180 ? unrotatedHeight - y - height : x;
		int uw = rotation == 180 ? width : height;
		int uh = rotation == 180 ? height : width;
		std::vector<unsigned char> unrotated((size_t)uw * uh * 4);
		bool drawn = draw(unrotatedWidth, unrotatedHeight, ux, uy, uw, uh, unrotated.data());
		for (int j = 0; j < height; ++j)
		{
			for (int i = 0; i < width; ++i)
			{
				int px = x + i, py = y + j;
				int u = rotation == 90 ? py : rotation == 180 ? unrotatedWidth - 1 - px : unrotatedWidth - 1 - py;
				int v = rotation == 90 ? unrotatedHeight - 1 - px : rotation == 180 ? unrotatedHeight - 1 - py : px;
				memcpy(pixels + ((size_t)j * width + i) * 4, unrotated.data() + ((size_t)(v - uy) * uw + (u - ux)) * 4, 4);
			}
		}
		return drawn;
	}

	bool Document::RenderTile(int page, int pageWidth, int pageHeight,
	                          int x, int y, int width, int height,
	                          unsigned char* pixels, bool rgba)
	{
		if (!m_private->isPdf)
			return DrawTile(page, pageWidth, pageHeight, x, y, width, height, pixels, rgba);

		// PDFs: the page from the file (if it has one there), which core's reader draws turned as
		// in the file, turned further as the editor turned it (rotatePage); sdkjs draws its objects
		// unrotated, into a buffer of their own (doctrenderer's graphics clear the buffer to
		// transparent white), turned as the page is, over the page
		std::wstring index = std::to_wstring(page);
		int origin = (int)m_private->RunNumber(L"eoEngine.pageOrigin(" + index + L")");
		int fileOrigin = (int)m_private->RunNumber(L"eoEngine.fileOrigin(" + index + L")");
		int pageRotation = (int)m_private->RunNumber(L"eoEngine.pageRotation(" + index + L")");
		int objectRotation = (int)m_private->RunNumber(L"eoEngine.objectRotation(" + index + L")");
		DrawTurned(pageRotation, pageWidth, pageHeight, x, y, width, height, pixels,
			[&](int w, int h, int tx, int ty, int tw, int th, unsigned char* target)
			{
				if (origin < 0 || !m_private->pdfPages->RenderTile(origin, w, h, tx, ty, tw, th, target, rgba, false))
					memset(target, 0xFF, (size_t)tw * th * 4);
				else
					DrawStamps(m_private->RunNumbers(L"eoEngine.stampAreas(" + index + L")"), origin, w, h, tx, ty, tw, th, target, rgba, false);
				return true;
			});
		std::vector<unsigned char> objects((size_t)width * height * 4);
		bool drawn = DrawTurned(objectRotation, pageWidth, pageHeight, x, y, width, height, objects.data(),
			[&](int w, int h, int tx, int ty, int tw, int th, unsigned char* target)
			{
				bool drawn = DrawTile(page, w, h, tx, ty, tw, th, target, rgba);
				// Signatures that weren't changed are pictures in the file, also of pages made editable
				if (drawn && fileOrigin >= 0)
					m_private->pdfPages->DrawFields(fileOrigin, m_private->RunNumbers(L"eoEngine.pictureFields(" + index + L")"),
						w, h, tx, ty, tw, th, target, rgba);
				return drawn;
			});
		// The objects over the page, by their opacity (the byte order is the same in both)
		auto drawOver = [pixels](const std::vector<unsigned char>& over)
		{
			for (size_t i = 0; i < over.size(); i += 4)
			{
				unsigned int alpha = over[i + 3];
				if (alpha == 0)
					continue;
				for (size_t c = 0; c < 3; ++c)
					pixels[i + c] = (unsigned char)((over[i + c] * alpha + pixels[i + c] * (255 - alpha) + 127) / 255);
			}
		};
		drawOver(objects);
		// The stamps of a page made editable: over its content, which sdkjs draws
		std::vector<int> stamped = origin < 0 && fileOrigin >= 0 ? m_private->RunNumbers(L"eoEngine.stampAreas(" + index + L")") : std::vector<int>();
		if (!stamped.empty())
		{
			std::vector<unsigned char> stamps((size_t)width * height * 4);
			DrawTurned(pageRotation, pageWidth, pageHeight, x, y, width, height, stamps.data(),
				[&](int w, int h, int tx, int ty, int tw, int th, unsigned char* target)
				{
					DrawStamps(stamped, fileOrigin, w, h, tx, ty, tw, th, target, rgba, true);
					return true;
				});
			drawOver(stamps);
		}
		return drawn;
	}

	// The stamps that weren't changed: what core's reader draws with its annotations where they are,
	// with the page under them or alone (what differs from the page without its annotations)
	void Document::DrawStamps(const std::vector<int>& areas, int origin, int pageWidth, int pageHeight,
	                          int x, int y, int width, int height, unsigned char* pixels, bool rgba, bool alone)
	{
		std::vector<unsigned char> annotated, plain;
		for (size_t i = 0; i + 3 < areas.size(); i += 4)
		{
			// Of the page (0 to 10000) in the tile's pixels, and those it touches
			int left = std::max(0, (int)((long long)areas[i] * pageWidth / 10000) - x - 1);
			int top = std::max(0, (int)((long long)areas[i + 1] * pageHeight / 10000) - y - 1);
			int right = std::min(width, (int)((long long)areas[i + 2] * pageWidth / 10000) - x + 2);
			int bottom = std::min(height, (int)((long long)areas[i + 3] * pageHeight / 10000) - y + 2);
			if (left >= right || top >= bottom)
				continue;
			if (annotated.empty())
			{
				annotated.resize((size_t)width * height * 4);
				if (!m_private->pdfPages->RenderTile(origin, pageWidth, pageHeight, x, y, width, height, annotated.data(), rgba, true))
					return;
				if (alone)
				{
					plain.resize(annotated.size());
					if (!m_private->pdfPages->RenderTile(origin, pageWidth, pageHeight, x, y, width, height, plain.data(), rgba, false))
						return;
				}
			}
			for (int row = top; row < bottom; ++row)
			{
				size_t start = ((size_t)row * width + left) * 4;
				if (!alone)
				{
					memcpy(pixels + start, annotated.data() + start, (size_t)(right - left) * 4);
					continue;
				}
				for (size_t i = start; i < start + (size_t)(right - left) * 4; i += 4)
				{
					if (memcmp(annotated.data() + i, plain.data() + i, 3) == 0)
						continue;
					memcpy(pixels + i, annotated.data() + i, 3);
					pixels[i + 3] = 255;
				}
			}
		}
	}

	// sdkjs' drawing of the area: the document's pages, PDFs' objects
	bool Document::DrawTile(int page, int pageWidth, int pageHeight,
	                        int x, int y, int width, int height,
	                        unsigned char* pixels, bool rgba)
	{
		if (!m_private->Run(L"eoEngine.beginTile();") || !AttachTile(pixels, width, height, rgba))
			return false;

		std::wstring draw = L"eoEngine.drawTile(" +
			std::to_wstring(page) + L", " + std::to_wstring(pageWidth) + L", " + std::to_wstring(pageHeight) + L", " +
			std::to_wstring(x) + L", " + std::to_wstring(y) + L", " + std::to_wstring(width) + L", " + std::to_wstring(height) + L");";
		bool drawn = m_private->Run(draw);
		// Textures and patterns the tile has for the first time become files (engine.js' imageFile),
		// which the graphics draw from: once they are written, the tile is drawn again
		if (drawn && m_private->RunNumber(L"window.eoImages || window.eoFileFonts ? 1 : 0") == 1)
		{
			WriteImages();
			if (m_private->isPdf)
				AddFileFonts();
			drawn = m_private->Run(L"eoEngine.beginTile();") && AttachTile(pixels, width, height, rgba) && m_private->Run(draw);
		}
		return drawn;
	}
}
