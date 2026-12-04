# Deletes seeded demo reports (ids "demo-*") and all incidents so a recording starts clean.
# usage: python3 reset-demo.py [--yes]   (lists first; deletes only with --yes)
import json, os, sys, urllib.request
T = json.load(open(os.path.expanduser("~/.config/configstore/firebase-tools.json")))["tokens"]["access_token"]
B = "https://firestore.googleapis.com/v1/projects/blackout-a0bf5/databases/(default)/documents"
def req(url, method=None):
    r = urllib.request.Request(url, method=method, headers={"Authorization": "Bearer " + T})
    with urllib.request.urlopen(r) as f: body = f.read(); return json.loads(body) if body else {}
docs = lambda c: req(f"{B}/{c}?pageSize=300").get("documents", [])
reports = [d for d in docs("reports") if d["name"].split("/")[-1].startswith("demo-")]
incidents = docs("incidents")
others = [d["name"].split("/")[-1] for d in docs("reports") if not d["name"].split("/")[-1].startswith("demo-")]
print(f"{len(reports)} demo reports, {len(incidents)} incidents; non-demo reports kept: {others}")
if "--yes" in sys.argv:
    for d in reports + incidents: req("https://firestore.googleapis.com/v1/" + d["name"], method="DELETE")
    print("deleted")
