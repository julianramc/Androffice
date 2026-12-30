#pragma once

#include "DesktopEditor/graphics/pro/Graphics.h"

namespace eo
{
	// Draws with core's graphics everything but the text: what is behind the text of a page whose text
	// is edited (DrawingDocument::RenderTile). Core's reader has no such mode, and this is what it asks
	// of a renderer, passed on
	class NoTextRenderer : public NSGraphics::IGraphicsRenderer
	{
	public:
		explicit NoTextRenderer(NSGraphics::IGraphicsRenderer* renderer) : m_to(renderer) {}
		~NoTextRenderer() override { RELEASEOBJECT(m_to); }

		// The text, and its outlines (bold that is made by drawing around the letters)
		HRESULT CommandDrawTextCHAR(const LONG&, const double&, const double&, const double&, const double&) override { return S_OK; }
		HRESULT CommandDrawText(const std::wstring&, const double&, const double&, const double&, const double&) override { return S_OK; }
		HRESULT CommandDrawTextExCHAR(const LONG&, const LONG&, const double&, const double&, const double&, const double&) override { return S_OK; }
		HRESULT CommandDrawTextEx(const std::wstring&, const unsigned int*, const unsigned int, const double&, const double&, const double&, const double&) override { return S_OK; }
		HRESULT CommandDrawTextCHAR2(unsigned int*, const unsigned int&, const unsigned int&, const double&, const double&, const double&, const double&) override { return S_OK; }
		HRESULT BeginCommand(const DWORD& lType) override { m_strokesText = m_strokesText || lType == c_nStrokeTextType; return m_to->BeginCommand(lType); }
		HRESULT EndCommand(const DWORD& lType) override { m_strokesText = m_strokesText && lType != c_nStrokeTextType; return m_to->EndCommand(lType); }
		HRESULT DrawPath(const LONG& nType) override { return m_strokesText ? S_OK : m_to->DrawPath(nType); }

		HRESULT get_Type(LONG* lType) override { return m_to->get_Type(lType); }
		HRESULT NewPage() override { return m_to->NewPage(); }
		HRESULT get_Height(double* dHeight) override { return m_to->get_Height(dHeight); }
		HRESULT put_Height(const double& dHeight) override { return m_to->put_Height(dHeight); }
		HRESULT get_Width(double* dWidth) override { return m_to->get_Width(dWidth); }
		HRESULT put_Width(const double& dWidth) override { return m_to->put_Width(dWidth); }
		HRESULT get_DpiX(double* dDpiX) override { return m_to->get_DpiX(dDpiX); }
		HRESULT get_DpiY(double* dDpiY) override { return m_to->get_DpiY(dDpiY); }
		HRESULT get_PenColor(LONG* lColor) override { return m_to->get_PenColor(lColor); }
		HRESULT put_PenColor(const LONG& lColor) override { return m_to->put_PenColor(lColor); }
		HRESULT get_PenAlpha(LONG* lAlpha) override { return m_to->get_PenAlpha(lAlpha); }
		HRESULT put_PenAlpha(const LONG& lAlpha) override { return m_to->put_PenAlpha(lAlpha); }
		HRESULT get_PenSize(double* dSize) override { return m_to->get_PenSize(dSize); }
		HRESULT put_PenSize(const double& dSize) override { return m_to->put_PenSize(dSize); }
		HRESULT get_PenDashStyle(BYTE* val) override { return m_to->get_PenDashStyle(val); }
		HRESULT put_PenDashStyle(const BYTE& val) override { return m_to->put_PenDashStyle(val); }
		HRESULT get_PenLineStartCap(BYTE* val) override { return m_to->get_PenLineStartCap(val); }
		HRESULT put_PenLineStartCap(const BYTE& val) override { return m_to->put_PenLineStartCap(val); }
		HRESULT get_PenLineEndCap(BYTE* val) override { return m_to->get_PenLineEndCap(val); }
		HRESULT put_PenLineEndCap(const BYTE& val) override { return m_to->put_PenLineEndCap(val); }
		HRESULT get_PenLineJoin(BYTE* val) override { return m_to->get_PenLineJoin(val); }
		HRESULT put_PenLineJoin(const BYTE& val) override { return m_to->put_PenLineJoin(val); }
		HRESULT get_PenDashOffset(double* dOffset) override { return m_to->get_PenDashOffset(dOffset); }
		HRESULT put_PenDashOffset(const double& dOffset) override { return m_to->put_PenDashOffset(dOffset); }
		HRESULT get_PenAlign(LONG* lAlign) override { return m_to->get_PenAlign(lAlign); }
		HRESULT put_PenAlign(const LONG& lAlign) override { return m_to->put_PenAlign(lAlign); }
		HRESULT get_PenMiterLimit(double* dOffset) override { return m_to->get_PenMiterLimit(dOffset); }
		HRESULT put_PenMiterLimit(const double& dOffset) override { return m_to->put_PenMiterLimit(dOffset); }
		HRESULT PenDashPattern(double* pPattern, LONG lCount) override { return m_to->PenDashPattern(pPattern, lCount); }
		HRESULT get_BrushType(LONG* lType) override { return m_to->get_BrushType(lType); }
		HRESULT put_BrushType(const LONG& lType) override { return m_to->put_BrushType(lType); }
		HRESULT get_BrushColor1(LONG* lColor) override { return m_to->get_BrushColor1(lColor); }
		HRESULT put_BrushColor1(const LONG& lColor) override { return m_to->put_BrushColor1(lColor); }
		HRESULT get_BrushAlpha1(LONG* lAlpha) override { return m_to->get_BrushAlpha1(lAlpha); }
		HRESULT put_BrushAlpha1(const LONG& lAlpha) override { return m_to->put_BrushAlpha1(lAlpha); }
		HRESULT get_BrushColor2(LONG* lColor) override { return m_to->get_BrushColor2(lColor); }
		HRESULT put_BrushColor2(const LONG& lColor) override { return m_to->put_BrushColor2(lColor); }
		HRESULT get_BrushAlpha2(LONG* lAlpha) override { return m_to->get_BrushAlpha2(lAlpha); }
		HRESULT put_BrushAlpha2(const LONG& lAlpha) override { return m_to->put_BrushAlpha2(lAlpha); }
		HRESULT get_BrushTexturePath(std::wstring* bsPath) override { return m_to->get_BrushTexturePath(bsPath); }
		HRESULT put_BrushTexturePath(const std::wstring& bsPath) override { return m_to->put_BrushTexturePath(bsPath); }
		HRESULT get_BrushTextureImage(Aggplus::CImage** pImage) override { return m_to->get_BrushTextureImage(pImage); }
		HRESULT put_BrushTextureImage(Aggplus::CImage* pImage) override { return m_to->put_BrushTextureImage(pImage); }
		HRESULT get_BrushTextureMode(LONG* lMode) override { return m_to->get_BrushTextureMode(lMode); }
		HRESULT put_BrushTextureMode(const LONG& lMode) override { return m_to->put_BrushTextureMode(lMode); }
		HRESULT get_BrushTextureAlpha(LONG* lTxAlpha) override { return m_to->get_BrushTextureAlpha(lTxAlpha); }
		HRESULT put_BrushTextureAlpha(const LONG& lTxAlpha) override { return m_to->put_BrushTextureAlpha(lTxAlpha); }
		HRESULT get_BrushTransform(Aggplus::CMatrix& oMatrix) override { return m_to->get_BrushTransform(oMatrix); }
		HRESULT put_BrushTransform(const Aggplus::CMatrix& oMatrix) override { return m_to->put_BrushTransform(oMatrix); }
		HRESULT get_BrushLinearAngle(double* dAngle) override { return m_to->get_BrushLinearAngle(dAngle); }
		HRESULT put_BrushLinearAngle(const double& dAngle) override { return m_to->put_BrushLinearAngle(dAngle); }
		HRESULT get_BrushOffset(double& offsetX, double& offsetY) const override { return m_to->get_BrushOffset(offsetX, offsetY); }
		HRESULT put_BrushOffset(const double& offsetX, const double& offsetY) override { return m_to->put_BrushOffset(offsetX, offsetY); }
		HRESULT get_BrushScale(bool& isScale, double& scaleX, double& scaleY) const override { return m_to->get_BrushScale(isScale, scaleX, scaleY); }
		HRESULT put_BrushScale(bool isScale, const double& scaleX, const double& scaleY) override { return m_to->put_BrushScale(isScale, scaleX, scaleY); }
		HRESULT BrushRect(const INT& val, const double& left, const double& top, const double& width, const double& height) override { return m_to->BrushRect(val, left, top, width, height); }
		HRESULT BrushBounds(const double& left, const double& top, const double& width, const double& height) override { return m_to->BrushBounds(left, top, width, height); }
		HRESULT put_BrushGradientColors(LONG* lColors, double* pPositions, LONG nCount) override { return m_to->put_BrushGradientColors(lColors, pPositions, nCount); }
		HRESULT get_FontName(std::wstring* bsName) override { return m_to->get_FontName(bsName); }
		HRESULT put_FontName(const std::wstring& bsName) override { return m_to->put_FontName(bsName); }
		HRESULT get_FontPath(std::wstring* bsName) override { return m_to->get_FontPath(bsName); }
		HRESULT put_FontPath(const std::wstring& bsName) override { return m_to->put_FontPath(bsName); }
		HRESULT get_FontSize(double* dSize) override { return m_to->get_FontSize(dSize); }
		HRESULT put_FontSize(const double& dSize) override { return m_to->put_FontSize(dSize); }
		HRESULT get_FontStyle(LONG* lStyle) override { return m_to->get_FontStyle(lStyle); }
		HRESULT put_FontStyle(const LONG& lStyle) override { return m_to->put_FontStyle(lStyle); }
		HRESULT get_FontStringGID(INT* bGID) override { return m_to->get_FontStringGID(bGID); }
		HRESULT put_FontStringGID(const INT& bGID) override { return m_to->put_FontStringGID(bGID); }
		HRESULT get_FontCharSpace(double* dSpace) override { return m_to->get_FontCharSpace(dSpace); }
		HRESULT put_FontCharSpace(const double& dSpace) override { return m_to->put_FontCharSpace(dSpace); }
		HRESULT get_FontFaceIndex(int* lFaceIndex) override { return m_to->get_FontFaceIndex(lFaceIndex); }
		HRESULT put_FontFaceIndex(const int& lFaceIndex) override { return m_to->put_FontFaceIndex(lFaceIndex); }
		HRESULT PathCommandMoveTo(const double& x, const double& y) override { return m_to->PathCommandMoveTo(x, y); }
		HRESULT PathCommandLineTo(const double& x, const double& y) override { return m_to->PathCommandLineTo(x, y); }
		HRESULT PathCommandLinesTo(double* points, const int& count) override { return m_to->PathCommandLinesTo(points, count); }
		HRESULT PathCommandCurveTo(const double& x1, const double& y1, const double& x2, const double& y2, const double& x3, const double& y3) override { return m_to->PathCommandCurveTo(x1, y1, x2, y2, x3, y3); }
		HRESULT PathCommandCurvesTo(double* points, const int& count) override { return m_to->PathCommandCurvesTo(points, count); }
		HRESULT PathCommandArcTo(const double& x, const double& y, const double& w, const double& h, const double& startAngle, const double& sweepAngle) override { return m_to->PathCommandArcTo(x, y, w, h, startAngle, sweepAngle); }
		HRESULT PathCommandClose() override { return m_to->PathCommandClose(); }
		HRESULT PathCommandEnd() override { return m_to->PathCommandEnd(); }
		HRESULT PathCommandStart() override { return m_to->PathCommandStart(); }
		HRESULT PathCommandGetCurrentPoint(double* x, double* y) override { return m_to->PathCommandGetCurrentPoint(x, y); }
		HRESULT PathCommandTextCHAR(const LONG& c, const double& x, const double& y, const double& w, const double& h) override { return m_to->PathCommandTextCHAR(c, x, y, w, h); }
		HRESULT PathCommandText(const std::wstring& bsText, const double& x, const double& y, const double& w, const double& h) override { return m_to->PathCommandText(bsText, x, y, w, h); }
		HRESULT PathCommandTextExCHAR(const LONG& c, const LONG& gid, const double& x, const double& y, const double& w, const double& h) override { return m_to->PathCommandTextExCHAR(c, gid, x, y, w, h); }
		HRESULT PathCommandTextEx(const std::wstring& sText, const unsigned int* pGids, const unsigned int nGidsCount, const double& x, const double& y, const double& w, const double& h) override { return m_to->PathCommandTextEx(sText, pGids, nGidsCount, x, y, w, h); }
		HRESULT DrawImage(IGrObject* pImage, const double& x, const double& y, const double& w, const double& h) override { return m_to->DrawImage(pImage, x, y, w, h); }
		HRESULT DrawImageFromFile(const std::wstring& a0, const double& x, const double& y, const double& w, const double& h, const BYTE& lAlpha) override { return m_to->DrawImageFromFile(a0, x, y, w, h, lAlpha); }
		HRESULT GetCommandParams(double* dAngle, double* dLeft, double* dTop, double* dWidth, double* dHeight, DWORD* lFlags) override { return m_to->GetCommandParams(dAngle, dLeft, dTop, dWidth, dHeight, lFlags); }
		HRESULT SetCommandParams(double dAngle, double dLeft, double dTop, double dWidth, double dHeight, DWORD lFlags) override { return m_to->SetCommandParams(dAngle, dLeft, dTop, dWidth, dHeight, lFlags); }
		HRESULT SetBaseTransform(const double& m1, const double& m2, const double& m3, const double& m4, const double& m5, const double& m6) override { return m_to->SetBaseTransform(m1, m2, m3, m4, m5, m6); }
		HRESULT SetTransform(const double& m1, const double& m2, const double& m3, const double& m4, const double& m5, const double& m6) override { return m_to->SetTransform(m1, m2, m3, m4, m5, m6); }
		HRESULT GetTransform(double *pdA, double *pdB, double *pdC, double *pdD, double *pdE, double *pdF) override { return m_to->GetTransform(pdA, pdB, pdC, pdD, pdE, pdF); }
		HRESULT ResetTransform() override { return m_to->ResetTransform(); }
		HRESULT get_ClipMode(LONG* plMode) override { return m_to->get_ClipMode(plMode); }
		HRESULT put_ClipMode(const LONG& lMode) override { return m_to->put_ClipMode(lMode); }
		HRESULT CommandLong(const LONG& lType, const LONG& lCommand) override { return m_to->CommandLong(lType, lCommand); }
		HRESULT CommandDouble(const LONG& lType, const double& dCommand) override { return m_to->CommandDouble(lType, dCommand); }
		HRESULT CommandString(const LONG& lType, const std::wstring& sCommand) override { return m_to->CommandString(lType, sCommand); }
		HRESULT StartConvertCoordsToIdentity() override { return m_to->StartConvertCoordsToIdentity(); }
		HRESULT EndConvertCoordsToIdentity() override { return m_to->EndConvertCoordsToIdentity(); }
		HRESULT IsExistAdditionalParam(const int& type) override { return m_to->IsExistAdditionalParam(type); }
		HRESULT GetAdditionalParam(const int& type, std::string& result) override { return m_to->GetAdditionalParam(type, result); }
		HRESULT IsSupportAdvancedCommand(const IAdvancedCommand::AdvancedCommandType& type) override { return m_to->IsSupportAdvancedCommand(type); }
		HRESULT AdvancedCommand(IAdvancedCommand* command) override { return m_to->AdvancedCommand(command); }
		HRESULT put_LayerOpacity(double dValue) override { return m_to->put_LayerOpacity(dValue); }
		void put_BrushGradInfo(void* pGradInfo) override { m_to->put_BrushGradInfo(pGradInfo); }
		void put_BlendMode(const unsigned int& nBlendMode) override { m_to->put_BlendMode(nBlendMode); }
		void SetImageCache(NSImages::IImageFilesCache* pCache) override { m_to->SetImageCache(pCache); }
		void SetFontManager(NSFonts::IFontManager* pManager) override { m_to->SetFontManager(pManager); }
		void CheckFontManager() override { m_to->CheckFontManager(); }
		NSFonts::IFontManager* GetFontManager() override { return m_to->GetFontManager(); }
		void CloseFont() override { m_to->CloseFont(); }
		void ClearInstallFont() override { m_to->ClearInstallFont(); }
		void SetSwapRGB(bool bValue) override { m_to->SetSwapRGB(bValue); }
		void SetTileImageDpi(const double& dDpi) override { m_to->SetTileImageDpi(dDpi); }
		void Save() override { m_to->Save(); }
		void Restore() override { m_to->Restore(); }
		void CreateFromBgraFrame(CBgraFrame* pFrame) override { m_to->CreateFromBgraFrame(pFrame); }
		void SetCoordTransformOffset(double dOffsetX, double dOffsetY) override { m_to->SetCoordTransformOffset(dOffsetX, dOffsetY); }
		void SavePen(NSStructures::CPen& oPen) override { m_to->SavePen(oPen); }
		void RestorePen(const NSStructures::CPen& oPen) override { m_to->RestorePen(oPen); }
		void SaveBrush(NSStructures::CBrush& oBrush) override { m_to->SaveBrush(oBrush); }
		void RestoreBrush(const NSStructures::CBrush& oBrush) override { m_to->RestoreBrush(oBrush); }
		void put_GlobalAlphaEnabled(const bool& bEnabled, const double& dVal) override { m_to->put_GlobalAlphaEnabled(bEnabled, dVal); }
		void put_IntegerGrid(const bool& bEnabled) override { m_to->put_IntegerGrid(bEnabled); }
		bool get_IntegerGrid() override { return m_to->get_IntegerGrid(); }
		void AddRect(const double& x, const double& y, const double& w, const double& h) override { m_to->AddRect(x, y, w, h); }
		void SetFontAttack() override { m_to->SetFontAttack(); }
		void Create(BYTE* pPixels, const Aggplus::CDoubleRect& oRect, LONG lWidthControl, LONG lHeightControl, Aggplus::CDIB* pDib) override { m_to->Create(pPixels, oRect, lWidthControl, lHeightControl, pDib); }
		void CreateFlip(BYTE* pPixels, const Aggplus::CDoubleRect& oRect, LONG lWidthControl, LONG lHeightControl, Aggplus::CDIB* pDib) override { m_to->CreateFlip(pPixels, oRect, lWidthControl, lHeightControl, pDib); }
		Aggplus::CMatrix* GetFullTransform() override { return m_to->GetFullTransform(); }
		Aggplus::CMatrix* GetTransformMatrix() override { return m_to->GetTransformMatrix(); }
		void CalculateFullTransform() override { m_to->CalculateFullTransform(); }
		void PathCommandRect(double x, double y, double w, double h) override { m_to->PathCommandRect(x, y, w, h); }
		Aggplus::CMatrix* GetCoordTransform() override { return m_to->GetCoordTransform(); }
		void Fill() override { m_to->Fill(); }
		void Stroke() override { m_to->Stroke(); }
		double GetPixW() override { return m_to->GetPixW(); }
		double GetPixH() override { return m_to->GetPixH(); }
		void SetAlphaMask(Aggplus::CAlphaMask* pAlphaMask) override { m_to->SetAlphaMask(pAlphaMask); }
		Aggplus::CSoftMask* CreateSoftMask(bool bAlpha) override { return m_to->CreateSoftMask(bAlpha); }
		void SetSoftMask(Aggplus::CSoftMask* pSoftMask) override { m_to->SetSoftMask(pSoftMask); }
		void drawHorLine(BYTE align, double y, double x, double r, double penW) override { m_to->drawHorLine(align, y, x, r, penW); }
		void drawHorLine2(BYTE align, double y, double x, double r, double penW) override { m_to->drawHorLine2(align, y, x, r, penW); }
		void drawVerLine(BYTE align, double x, double y, double b, double penW) override { m_to->drawVerLine(align, x, y, b, penW); }
		void drawHorLineExt(BYTE align, double y, double x, double r, double penW, double leftMW, double rightMW) override { m_to->drawHorLineExt(align, y, x, r, penW, leftMW, rightMW); }

	private:
		NSGraphics::IGraphicsRenderer* m_to;
		bool m_strokesText = false;
	};
}
