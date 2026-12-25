# Writing by hand on a PDF with a pen: the strokes are saved as ink annotations, which other
# readers show, a finger draws nothing
# (an ordinary PDF: the sample is a form made for filling in, where nothing can be drawn)
cat > "$OUT/ordinary.pdf" << 'PDF'
%PDF-1.4
1 0 obj
<< /Type /Catalog /Pages 2 0 R >>
endobj
2 0 obj
<< /Type /Pages /Kids [3 0 R] /Count 1 >>
endobj
3 0 obj
<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>
endobj
4 0 obj
<< /Length 46 >>
stream
BT /F1 24 Tf 72 740 Td (An ordinary PDF) Tj ET
endstream
endobj
5 0 obj
<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>
endobj
xref
0 6
0000000000 65535 f 
0000000009 00000 n 
0000000058 00000 n 
0000000115 00000 n 
0000000241 00000 n 
0000000337 00000 n 
trailer
<< /Size 6 /Root 1 0 R >>
startxref
407
%%EOF
PDF
open_document "$OUT/ordinary.pdf" || return
tap_tool "Draw"
sleep 3
expect 'content-desc="Finish writing"'
pen_line 300 800 800 900
pen_line 300 1100 800 1050
wait_changed
sleep 3
shot pdf-ink-drawn
adb shell input swipe 500 1500 700 1200 300
sleep 2
tap_desc "Finish writing"
sleep 2
expect 'id/editorToolbar"'
close_and_pull
strokes=$(grep -a -o "/Subtype */Ink" "$OUT/$NAME" | wc -l)
[ "$strokes" -eq 2 ] || fail "$strokes ink annotations saved, not 2"
