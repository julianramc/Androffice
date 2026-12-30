#pragma once

#include <functional>
#include <string>
#include <string_view>

namespace eo
{
	// Core's PDF writer takes the sizes of a page (MediaBox, CropBox) as if they were always written in
	// it: those kept apart in the file ("/CropBox 8 0 R", as iLovePDF leaves them) end the app when an
	// annotation or a link of the page is written, and make its paper an A4.
	// What to add to the end of such a file, as a PDF is updated, so that its pages have their sizes in
	// them; nothing for the others, and for what can't be read this simply.
	// inflate: what a deflated stream has, empty if it can't
	std::string PageBoxesUpdate(std::string_view pdf, const std::function<std::string(std::string_view)>& inflate);
}
