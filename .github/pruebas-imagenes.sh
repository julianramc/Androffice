#!/bin/bash
# Prints the pictures of a directory, small, to the log
dir=$1
[ -d "$dir" ] || exit 0
sudo chmod -R a+rwX "$dir"
python3 -m pip install -q pillow 2>/dev/null || python3 -m pip install -q --break-system-packages pillow
python3 - "$dir" <<'PY'
import base64, io, pathlib, sys
from PIL import Image
for path in sorted(pathlib.Path(sys.argv[1]).rglob("*.png"))[:60]:
    image = Image.open(path).convert("RGB")
    image.thumbnail((1000, 1000))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=60)
    data = base64.b64encode(out.getvalue()).decode()
    print("@@IMG " + str(path.relative_to(sys.argv[1])))
    for i in range(0, len(data), 4000):
        print("@@ " + data[i:i + 4000])
    print("@@END")
PY
