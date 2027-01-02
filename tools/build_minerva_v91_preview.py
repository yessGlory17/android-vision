#!/usr/bin/env python3
"""Build the original offline, self-contained V9.1 preview from modular repository assets."""
import base64, json, re, hashlib
from pathlib import Path
import sys
root=Path(__file__).resolve().parents[1]/"app/src/main/assets/minerva_v9"
source=(root/"preview.html").read_text(encoding="utf-8")
manifest=json.loads((root/"manifest.json").read_text(encoding="utf-8"))
data={k:"data:image/webp;base64,"+base64.b64encode((root/v["atlas"]).read_bytes()).decode("ascii") for k,v in manifest["clips"].items()}
result=re.sub(r"^const atlasSources=\{.*\};$",lambda _: "const atlasSources="+json.dumps(data,separators=(",",":"))+";",source,flags=re.M)
out=Path(sys.argv[1] if len(sys.argv)>1 else "Minerva_Spatial_V9_1_Living.html")
out.write_bytes(result.encode("utf-8"))
print(out, len(result.encode("utf-8")),hashlib.sha256(result.encode("utf-8")).hexdigest())
