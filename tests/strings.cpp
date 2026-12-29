// The app's strings to the engine's and back (src/JavaStrings.h). Built and run with the desktop tools

#include "JavaStrings.h"

#include <cstdio>

static int failed = 0;

static void Check(const char* name, bool ok)
{
	if (ok)
		return;
	std::fprintf(stderr, "FAIL strings: %s\n", name);
	++failed;
}

static std::wstring Wide(const std::u16string& text) { return eo::WideFromUtf16(text.data(), text.size()); }
static std::string Utf8(const std::u16string& text) { return eo::Utf8FromUtf16(text.data(), text.size()); }

int main()
{
	Check("letters", Wide(u"a\u00f1\u20ac") == L"a\u00f1\u20ac" && Utf8(u"a\u00f1\u20ac") == "a\xC3\xB1\xE2\x82\xAC");
	// An emoji is one letter for the engine and two units for Java
	Check("an emoji", Wide(u"\U0001F600!") == std::wstring{ (wchar_t)0x1F600, L'!' } && Utf8(u"\U0001F600!") == "\xF0\x9F\x98\x80!");
	Check("half an emoji", Wide(u"a\xD83D") == L"a\uFFFD" && Wide(u"\xDE00z") == L"\uFFFDz" && Utf8(u"\xD83Dz") == "\xEF\xBF\xBDz");
	Check("nothing", Wide(u"").empty() && Utf8(u"").empty() && eo::Utf16FromUtf8("").empty());

	Check("letters back", eo::Utf16FromUtf8("a\xC3\xB1\xE2\x82\xAC") == u"a\u00f1\u20ac");
	Check("an emoji back", eo::Utf16FromUtf8("\xF0\x9F\x98\x80!") == u"\U0001F600!");
	// Files have letters of old encodings, cut ones and ones that aren't any
	Check("Latin 1", eo::Utf16FromUtf8("ma\xF1" "ana") == u"ma\uFFFDana");
	Check("a letter cut at the end", eo::Utf16FromUtf8("a\xE2\x82") == u"a\uFFFD\uFFFD");
	Check("a half, a long one and one too high",
	      eo::Utf16FromUtf8("\xED\xA0\xBD") == u"\uFFFD\uFFFD\uFFFD" && eo::Utf16FromUtf8("\xC0\x80") == u"\uFFFD\uFFFD" &&
	      eo::Utf16FromUtf8("\xF4\x90\x80\x80") == u"\uFFFD\uFFFD\uFFFD\uFFFD");

	// The engine's own: sdkjs may cut a text between the halves of an emoji
	Check("the engine's to UTF-8", eo::Utf8FromWide(L"\u00f1\U0001F600") == "\xC3\xB1\xF0\x9F\x98\x80");
	Check("halves of the engine's", eo::Utf8FromWide(std::wstring{ (wchar_t)0xD83D, (wchar_t)0xDE00, (wchar_t)0xD83D }) == "\xF0\x9F\x98\x80\xEF\xBF\xBD");
	Check("no letter", eo::Utf8FromWide(std::wstring{ (wchar_t)0x110000 }) == "\xEF\xBF\xBD");
	Check("UTF-8 to the engine's", eo::WideFromUtf8("\xC3\xB1\xF0\x9F\x98\x80\xFF") == L"\u00f1\U0001F600\uFFFD");
	return failed == 0 ? 0 : 1;
}
