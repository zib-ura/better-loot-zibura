import publish as p, tempfile, sys, os, json, zipfile
from unittest.mock import patch
from pathlib import Path

def test_publish():
    with patch.object(p, "ROOT"), patch.object(p, "RELEASE"), patch.dict(os.environ), patch.object(sys, "argv"):
        with tempfile.TemporaryDirectory() as tmp, patch("requests.post") as post:
            p.ROOT=Path(tmp)
            p.RELEASE=p.ROOT/"release"
            logs=p.RELEASE/"changelog"
            logs.mkdir(parents=True)
            (logs/"default.md").write_text("base")
            (logs/"26.3.md").write_text("custom")
            (p.RELEASE/"config.json").write_text(json.dumps(dict(modrinth=dict(project_id="abc",environment="server_only"),curseforge=dict(project_id="123",sides=["Server"]))))
            for mc in ["26.1.2","26.2","26.3"]:
                d=p.ROOT/"projects"/(mc+"-fabric")
                (d/"build/libs").mkdir(parents=True)
                (d/"gradle.properties").write_text("version=1\nminecraft_version="+mc)
                with zipfile.ZipFile(d/"build/libs"/f"better_loot_zibura-1-{mc}-fabric.jar","w") as z:
                    z.writestr("fabric.mod.json","{}")
            for token in p.TOKENS.values(): os.environ[token]="dummy"
            post.return_value.status_code=200
            sys.argv=["publish","--mc","26.2","26.3"]
            p.main()
            assert not post.called
            sys.argv.append("--send")
            p.main()
            p.main()
            assert post.call_count==4
            assert [json.loads(next(iter(c.kwargs["files"].values()))[1])["changelog"] for c in post.call_args_list]==["base","base","custom","custom"]
            print("PASS")

if __name__ == "__main__":
    test_publish()
