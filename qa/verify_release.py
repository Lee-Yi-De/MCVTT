"""Validate the private Prism export against the compiled mod and its dependencies."""
from pathlib import Path
import json,hashlib,zipfile
root=Path(__file__).resolve().parent.parent
base="MCVTT-"+json.loads((root/"resources/fabric.mod.json").read_text())["version"]
jar=root/"dist"/(base+".jar")
with zipfile.ZipFile(jar) as z:
    assert 'star/ActionEditor.class' in z.namelist() and 'star/ActionForm.class' in z.namelist()
    assert z.testzip() is None
    config=json.loads(z.read("fabric.mod.json"))
    album=json.loads(z.read("assets/startable/models/item/card_album.json"))
    assert len(album["elements"])>=3 and "particle" in album["textures"]
    assert json.loads(z.read("data/startable/recipe/card_album.json"))["result"]["id"]=="startable:card_album"
    for name in ("CardAlbum","AlbumScreen","StartScreen","TutorialScreen","TutorialPages","Summons","SummonScreen","Profession","ProfessionScreen"):
        assert "star/"+name+".class" in z.namelist()
    assert config["name"]=="MCVTT" and config["depends"]["minecraft"]=="1.21.1"
    for cls in ["star.WorldMap","star.Zones$Atlas","star.Opportunity","star.Intent","star.ReactionDialog","star.Fights","star.Fights$Seat","star.RollDialog","star.ReportScreen","star.ZoneChat","star.Zones","star.ZoneScreen","star.ZoneServer","star.MonsterView","star.MonsterStyle","star.Handbook","star.Trail","star.WalkGrid","star.March","star.Party","star.Route","star.QuickActions","star.AimPanel",*sum(config["entrypoints"].values(),[])]:
        assert cls.replace(".","/")+".class" in z.namelist()
    for file in config["mixins"]:
        mix=json.loads(z.read(file))
        for c in mix["mixins"]+mix["client"]:
            assert (mix["package"]+"."+c).replace(".","/")+".class" in z.namelist()
    assert all(int.from_bytes(z.read(f)[6:8],"big")==65 for f in z.namelist() if f.endswith(".class"))
    assert not any(f.startswith(("qa/","net/minecraft/","net/fabricmc/")) for f in z.namelist())
    print("JAR metadata, Java 21 bytecode, client UI and mixin classes OK")
with zipfile.ZipFile(root/"dist"/(base+"-Prism-JEI.zip")) as z:
    assert z.testzip() is None
    assert z.read(".minecraft/mods/"+jar.name)==jar.read_bytes()
    assert len([k for k in z.namelist() if k.endswith(".jar")])==4
    for f in ("README.md","DM.md","PLAYER.md","IMPORT.md","CARDS.md","DICE.md","TESTING.md","FROST.md","examples/focus-training.json","examples/wind-training.json"):
        assert z.read(".minecraft/startable/"+f)==(root/f).read_bytes()
    assert not any(x in f for f in z.namelist() for x in ['..','/saves/','/build/','campaign.json','sources-v1.gz','pluto13.zip','smoke.jar'])
    assert b'OverrideCommands=false' in z.read("instance.cfg")
    for r in json.loads((root/"prism-lock.json").read_text()):
        assert hashlib.sha512(z.read(".minecraft/mods/"+r["name"])).hexdigest()==r["sha512"]
    print("Prism pinned dependencies, release JAR equality and guides OK")
