import json, zipfile, glob, urllib.request
api = "0.119.2+1.21.4"
url = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{api}/fabric-api-{api}.jar"
index = {"formatVersion": 1, "game": "minecraft", "versionId": "1.7.5-v23.4", "name": "Borsh Visual Client v23.4",
         "files": [], "dependencies": {"minecraft": "1.21.4", "fabric-loader": "0.16.10"}}
jar = next(p for p in glob.glob("build/libs/*.jar") if "sources" not in p)
with zipfile.ZipFile("BorshVisual-Client.mrpack", "w") as z:
    z.writestr("modrinth.index.json", json.dumps(index))
    z.write(jar, "overrides/mods/borshvisual.jar")
    z.writestr("overrides/mods/fabric-api.jar", urllib.request.urlopen(url).read())
