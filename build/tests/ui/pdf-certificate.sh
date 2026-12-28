# Signing a PDF with a certificate (made for this test: files/certificate.p12, "abc123"), and what is
# told of the signatures that a PDF has
adb shell am force-stop $PACKAGE
adb shell rm -f /data/data/$PACKAGE/files/signature.png
fill_downloads /src/build/tests/ui/files/certificate.p12 /src/document-templates/sample/sample.pdf
adb logcat -c
adb shell am start -n $PACKAGE/lib.pdftools.ui.SignPdfActivity > /dev/null
wait_for 'text="Only with a certificate"' 30
shot pdf-certificate-pad
tap_text "Only with a certificate"
sleep 1
tap_text "Choose a PDF"
pick_file sample.pdf
wait_for 'text="Page 1 of' 30
tap_text "Sign with a digital certificate (.p12, .pfx)"
pick_file certificate.p12
wait_for 'text="Password of the certificate"' 20
adb shell input text "zzz"
tap_text "Use"
wait_for 'text="That isn' 20
shot pdf-certificate-password
adb shell input keyevent KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL
adb shell input text "abc123"
tap_text "Use"
wait_for 'text="Certificate of Test Signer"' 30
expect 'Made by its owner'
tap_text "Put it here"
sleep 1
shot pdf-certificate-placed
tap_text "Sign and save"
sleep 4
[ -n "$(center 'text="SAVE"')" ] && tap_text "SAVE" || tap_text "Save"
wait_for 'text="(The PDF was saved|Saved)' 60
adb shell ls -la /sdcard/Download
signed=$(adb shell "ls -t /sdcard/Download/*.pdf | head -1" | tr -d '\r')
adb pull "$signed" "$OUT/pdf-certificate.pdf" > /dev/null || fail "no PDF was saved"
grep -a -q "ETSI.CAdES.detached" "$OUT/pdf-certificate.pdf" || fail "it has no signature"
shot pdf-certificate-saved
app_crashed && { fail "the app crashed"; crash_trace; }

# The signed one tells whose signature it has
tap_text "Choose a PDF"
pick_file "$(basename "$signed")"
wait_for 'text="Digitally signed by Test Signer. It hasn' 30
shot pdf-certificate-found
adb shell am force-stop $PACKAGE
fill_downloads
