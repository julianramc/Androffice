# Copying with format from a browser's page into a document, and from the document into a page
CHROME=com.android.chrome
adb shell 'echo "chrome --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line; chmod 644 /data/local/tmp/chrome-command-line'
adb shell am set-debug-app --persistent $CHROME
adb shell pm grant $CHROME android.permission.POST_NOTIFICATIONS
# The page comes from the device itself
cat > /tmp/serve.sh <<'END'
while read -r line; do [ ${#line} -gt 1 ] || break; done
cat /data/local/tmp/page.http
sleep 2
END
adb push /tmp/serve.sh /data/local/tmp/serve.sh > /dev/null 2>&1
adb shell 'toybox nc -s 127.0.0.1 -p 8765 -L sh /data/local/tmp/serve.sh > /dev/null 2>&1 &' > /dev/null 2>&1 &
sleep 1
# Chrome copies some spaces as ones that don't break
clip_has_text() {
    unzip -p "$OUT/$NAME" word/document.xml | sed 's/<[^>]*>//g; s/\xc2\xa0/ /g' | grep -q "one two three the list" || fail "$NAME doesn't have the page's text"
}
page() {
    { printf 'HTTP/1.0 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nContent-Length: %s\r\n\r\n' "${#1}"; printf '%s' "$1"; } > /tmp/page.http
    adb push /tmp/page.http /data/local/tmp/page.http > /dev/null 2>&1
    adb shell am start -a android.intent.action.VIEW -d "http://127.0.0.1:8765/$2" $CHROME > /dev/null
    for _ in $(seq 1 20); do
        screen > /tmp/chrome.xml
        grep -q -F "$3" /tmp/chrome.xml && return 0
        # What it asks the first time
        grep -q -F 'text="No thanks"' /tmp/chrome.xml && tap_text "No thanks"
        sleep 2
    done
    fail "Chrome doesn't show the page $2"
}
page "<h1>Shopping plan</h1><p>one <b>two</b> <span style='color:#ff0000;font-size:20pt'>three</span> <a href='https://example.com/list'>the list</a></p><ul><li>bread</li><li>milk</li></ul><table border=1><tr><td>price</td><td>5</td></tr></table>" from "Shopping plan"
shot docs-clipboard-page
adb shell input tap 540 1500
sleep 1
key KEYCODE_CTRL_LEFT KEYCODE_A
key KEYCODE_CTRL_LEFT KEYCODE_C
sleep 1
open_document /src/document-templates/sample/sample.docx || return
adb shell input tap 540 1300
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
key KEYCODE_CTRL_LEFT KEYCODE_V
wait_changed
sleep 2
shot docs-clipboard-pasted
key KEYCODE_CTRL_LEFT KEYCODE_A
key KEYCODE_CTRL_LEFT KEYCODE_C
sleep 2
close_and_pull
clip_has_text
[ "$(count_in_file word/document.xml 'w:color w:val="[Ff]{2}0000"')" -ge 1 ] || fail "the red word lost its color"
[ "$(count_in_file word/document.xml '<w:numPr>')" -ge 2 ] || fail "the list isn't one any more"
[ "$(count_in_file word/_rels/document.xml.rels 'https://example.com/list')" -ge 1 ] || fail "the link is lost"
unzip -p "$OUT/$NAME" word/document.xml | grep -o '<w:r>.\{0,400\}>two<' | tail -c 400 | grep -q '<w:b' || fail "the bold word lost it"
# Into another document, with its pictures
pictures=$(unzip -l "$OUT/$NAME" | grep -c 'word/media/')
open_document /src/document-templates/new/en-US/new.docx || return
adb shell input tap 540 900
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_V
wait_changed
sleep 2
shot docs-clipboard-other
close_and_pull
clip_has_text
[ "$pictures" -ge 1 ] && [ "$(unzip -l "$OUT/$NAME" | grep -c 'word/media/')" -lt 1 ] && fail "the $pictures pictures didn't come along"
# And into a page that shows what it gets
page "<meta name=viewport content='width=device-width'><title>paste</title><div id=e contenteditable style='height:300px;border:1px solid;overflow:hidden;width:300px'></div><pre id=o style='white-space:pre-wrap'>paste here</pre><script>e.focus();e.oninput=()=>{scrollTo(0,0);const q=s=>e.querySelectorAll(s).length;o.textContent='pasted '+e.innerText.replace(/\u00a0/g,' ').includes('one two three')+' tables '+q('table')+' items '+q('li')+' links '+q('a')+' bold '+[...e.querySelectorAll('*')].some(n=>n.textContent=='two'&&getComputedStyle(n).fontWeight>=600)}</script>" to "paste here"
adb shell input tap 540 500
sleep 1
key KEYCODE_CTRL_LEFT KEYCODE_V
sleep 3
shot docs-clipboard-out
expect 'pasted true tables'
got=$(screen | grep -o 'pasted true[^"]*' | head -1)
echo "$got" | grep -q 'tables [1-9][0-9]* items [1-9][0-9]* links [1-9][0-9]* bold true' || fail "the page got: $got"
adb shell am clear-debug-app
adb shell am force-stop $CHROME
