"""Fetch and verify ASM using the metadata in the pinned Fabric Loader."""
from pathlib import Path
import hashlib,json,zipfile,subprocess
folder=Path("build/runtime")
folder.mkdir(exist_ok=True)
with zipfile.ZipFile("build/deps/fabric.jar") as jar:
    items=json.loads(jar.read("fabric-installer.json"))["libraries"]["common"]
for entry in items:
    group,name,version=entry["name"].split(":")
    if group!="org.ow2.asm":continue
    file=folder/(name+"-"+version+".jar")
    if not file.exists():
        url=entry["url"]+group.replace(".","/")+"/"+name+"/"+version+"/"+file.name
        subprocess.run(["curl","-fsSL","--retry","2","--max-time","90",url,"-o",str(file)],check=True)
    if hashlib.sha256(file.read_bytes()).hexdigest()!=entry["sha256"]:
        raise ValueError(file)
