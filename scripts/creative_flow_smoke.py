"""Run on a disposable Android emulator with a built debug APK, never on user data."""
import base64, hashlib, json, re, subprocess, time
from pathlib import Path
from xml.etree import ElementTree as ET
PKG="com.padikit.studio"
OUT=Path("visual-smoke"); OUT.mkdir(exist_ok=True)
def adb(*args, data=None):
    return subprocess.run(["adb",*args],input=data,check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE).stdout
def shell(*args):
    return adb("shell",*args)
def capture(name):
    time.sleep(.8)
    (OUT/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
def nodes():
    shell("uiautomator","dump","/sdcard/flow.xml")
    return list(ET.fromstring(shell("cat","/sdcard/flow.xml")).iter("node"))
def find(label, exact=True, tries=6):
    for _ in range(tries):
        for node in nodes():
            vals=[node.get("text",""),node.get("content-desc","")]
            if any(v==label if exact else label in v for v in vals):
                b=[int(i) for i in re.findall(r"\d+",node.get("bounds",""))]
                if len(b)==4 and b[2]>b[0] and b[3]>b[1]: return b
        time.sleep(.7)
    raise AssertionError("Missing visible control: "+label)
def tap(label,exact=True):
    x,y,x2,y2=find(label,exact)
    shell("input","tap",str((x+x2)//2),str((y+y2)//2)); time.sleep(.65)
def layer(i,name,k,x,y,w,h,color,text=""):
    return dict(id=i,name=name,kind=k,x=x,y=y,width=w,height=h,argb=color,visible=True,locked=False,text=text)
def project(i,title,mode,w,h,unit,layers,modified,selected=None):
    return dict(version=1,id=i,title=title,mode=mode,modified=modified,zoom=1,panX=0,panY=0,selected=selected,
                document=dict(schema=3,canvas=dict(width=w,height=h,unit=unit,dpi=300),layers=layers),favorite=i=="fixture-nfc",folder="Sample designs",archived=False)
def launch():
    shell("am","start","-W","-n",PKG+"/.MainActivity");time.sleep(2)
def seed():
    shell("am","force-stop",PKG)
    shell("run-as",PKG,"mkdir","-p","files/projects")
    stickers=[]
    for i,(title,col) in enumerate(zip(["STICK","MOTO","MAKE","LOCAL","AFTER","PRINT"],[0xFFC4E498,0xFFF6C977,0xFF9CBBeA,0xFFF5B4C9,0xFFD9D2EF,0xFFB8D6BC])):
        x=24+(i%2)*88;y=22+(i//2)*85
        stickers.extend([layer(f"b{i}",f"Sticker {i+1:02d}","ELLIPSE",x,y,72,67,col),layer(f"t{i}",title,"TEXT",x+11,y+22,50,23,0xFF302843,title)])
    fixtures=[
        project("fixture-stickers","Sticker Collection","STUDIO",210,297,"MM",stickers,3,"b0"),
        project("fixture-nfc","NFC Card Design","CREATIVE",86,54,"MM",[layer("base","Card","RECTANGLE",0,0,86,54,0xFF202321),layer("name","Name","TEXT",8,15,70,19,0xFFFFDE59,"PADIKIT"),layer("caption","Caption","TEXT",8,39,70,8,0xFFFFFFFF,"Tap to connect")],2),
        project("fixture-social","Social Media Promo","CREATIVE",1080,1080,"PX",[layer("base","Background","RECTANGLE",0,0,91.44,91.44,0xFFDFC7F7),layer("accent","Accent","ELLIPSE",10,10,71,71,0xFF785AD1),layer("headline","Headline","TEXT",14,24,63,40,0xFFFFFFFF,"CREATE\nMAKE\nPRINT")],1)]
    for p in fixtures:
        adb("shell","-T",f"run-as {PKG} sh -c 'cat > files/projects/{p['id']}.json'",data=json.dumps(p).encode())
def saved():
    return json.loads(shell("run-as",PKG,"cat","files/projects/fixture-stickers.json"))["document"]
def edit_point():
    # Target a real anchor using the viewport and layer bounds, independent of pixel density.
    layer=saved()["layers"][0]
    pts=sum(layer["cut"]["loops"],[])+[[0,0],[layer["width"],layer["height"]]]
    xs,ys=zip(*pts)
    x,y,x2,y2=find("Cut contour")
    scale=.86*min((x2-x)/(max(xs)-min(xs)),(y2-y)/(max(ys)-min(ys)))
    px,py=pts[0]
    shell("input","tap",str(round((x+x2)/2+(px-(min(xs)+max(xs))/2)*scale)),
          str(round((y+y2)/2+(py-(min(ys)+max(ys))/2)*scale)))
    tap("Smooth");find("1 curved",False);capture("03aa-smooth")
    tap("Apply cut points");find("Cut points updated")
    doc=saved()
    assert doc["schema"]==4 and len(doc["layers"][0]["cut"]["handles"])==1
    tap("Undo")
    assert saved()["schema"]==5 and saved()["layers"][0]["cut"]["offsetStack"]["distances"]==[2]
def existing_detach():
    # A disposable transparent PNG with two disconnected filled rectangles.
    shell("am","force-stop",PKG)
    data=base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAIAAAABACAYAAADS1n9/AAAAyUlEQVR42u3csQ3CQBAAwTdyNzRCS1RAS27E9ZgGLCRE8DI7E37wumB14Y0BAEDOcvb4fOzH7MG+8druy++/NN1mD8Bc6+wBruZq23GMzxvSBogTQJwA4gQQJ4A4AcQJIE4AcQKIE0CcAOIEECeAOAHECSBOAHECiBNAnADiBBAngDgBxAkgTgBxAogTQJwA4gQQJ4A4AcQJIE4AcQKIE0CcAOIEECeAOAHECSBOAHECiBNAnADiTm8Fu77dYQPECQAAAAAA4O+9AbqXCdGR1FqCAAAAAElFTkSuQmCC")
    key=hashlib.sha256(data).hexdigest()
    shell("run-as",PKG,"mkdir","-p","files/assets")
    adb("shell","-T",f"run-as {PKG} sh -c 'cat > files/assets/{key}'",data=data)
    src=layer("pack","Pair","IMAGE",20,40,166,83,0xFFFFFFFF)
    src.update(asset=key,rotation=12)
    p=project("fixture-stickers","Split sample","STUDIO",210,297,"MM",[src],int(time.time()*1000),"pack")
    adb("shell","-T",f"run-as {PKG} sh -c 'cat > files/projects/fixture-stickers.json'",data=json.dumps(p).encode())
    launch();tap("Split sample",False);find("Cameo");tap("Trace")
    find("Trace Studio");tap("Outline");find("2 contours");capture("08a-outline")
    tap("Detection");find("Alpha threshold");capture("08b-detection")
    tap("Trace style");tap("Select area")
    x,y,x2,y2=find("Trace preview")
    shell("input","swipe",str(x+(x2-x)//12),str(y+(y2-y)//6),str((x+x2)//2),str(y2-(y2-y)//6),"600")
    find("1 contour");capture("08c-area");tap("Clear");find("2 contours")
    tap("Independent cut layer");tap("Trace Outer Edge");find("Created cut layer",False,tries=12)
    layers=saved()["layers"]
    assert len(layers)==2 and layers[0]["visible"] and layers[1]["kind"]=="CUT_PATH"
    assert len(layers[1]["cut"]["loops"])==2
    tap("Undo");assert len(saved()["layers"])==1
    tap("Redo");assert len(saved()["layers"])==2
    tap("Undo")
    p["modified"]=int(time.time()*1000)
    shell("am","force-stop",PKG)
    adb("shell","-T",f"run-as {PKG} sh -c 'cat > files/projects/fixture-stickers.json'",data=json.dumps(p).encode())
    launch();tap("Split sample",False);tap("Detach")
    find("2 stickers");capture("08-auto")
    tap("Trace and Detach");find("Detached 2 stickers",False,tries=12)
    layers=saved()["layers"]
    assert len(layers)==3 and not layers[0]["visible"] and layers[0]["asset"]==key
    assert all(l["visible"] and l["cut"]["loops"] and l["rotation"]==12 and l["width"]<83 for l in layers[1:])
    capture("09-pair");tap("Undo")
    restored=saved()["layers"]
    assert len(restored)==1 and restored[0]["asset"]==key and restored[0]["visible"]
    print("Two cropped, rotated stickers and Undo verified")
    # Return to the original fixture after Undo and exercise the real photo editor.
    tap("Layers");tap("Pair");tap("Select");tap("Photo")
    tap("Vivid");find("Strength %");tap("Before");find("Original");tap("Before")
    capture("10-photo");tap("Apply")
    assert saved()["layers"][0]["look"][2]==35
    tap("Quick actions");tap("Print check");find("effective DPI",False);capture("11-print-check");tap("Done")
    tap("Artboard 01");tap("Duplicate");find("Artboard 02")
    assert saved()["page"]==1 and saved()["others"][0]["layers"][0]["look"][2]==35
    tap("Artboard 02");tap("Versions");tap("Save version");find("Restore");capture("12-versions");tap("Done")
    tap("Quick actions");tap("Full screen");find("Page 2");capture("13-proof");tap("Close")
    tap("Back to projects");tap("Split sample",False);find("Artboard 02")
    print("Photo style, print check, duplicate page, checkpoint and resume passed")
def main():
    try:
        launch();seed();launch()
        find("My projects");find("New project",False);capture("01-dashboard-day")
        # The heading itself is not clickable; open the real thumbnail card instead.
        tap("Sticker Collection",False)
        find("Artboard 01");find("Selection");capture("02-editor-day")
        tap("Offset");find("Sticker offset");tap("2 mm");tap("Generate")
        find("Offset 2.0 mm",False,tries=12);capture("03-offset")
        tap("Select");find("Selection")
        tap("Edit points");find("Apply cut points");capture("03a-cut-nodes")
        edit_point();tap("Multi-select");find("Search layers");capture("03b-layer-lab")
        tap("Done");tap("Precision");capture("03c-precision")
        tap("Precision");tap("Pan");tap("Zoom in");tap("Zoom in");capture("03d-pan-zoom")
        tap("Fit artboard");tap("Pan on")
        tap("Offset");tap("Precision offset");find("Miter");capture("03e-vector-offset")
        tap("Apply");find("Applied 2.0 mm",False,tries=12)
        tap("Collapse panel");capture("04-canvas-expanded")
        tap("Canva");find("Image");find("Shapes");capture("05-creative-tools")
        tap("More");tap("Night theme");capture("06-editor-night")
        shell("settings","put","system","accelerometer_rotation","0")
        shell("settings","put","system","user_rotation","1");time.sleep(2)
        find("Artboard 01");capture("06a-wide")
        shell("settings","put","system","user_rotation","0");time.sleep(2)
        tap("Back to projects");find("My projects");capture("07-dashboard-night")
        existing_detach()
        print("Creative Flow UI smoke: dashboard, resume, panel, actual offset, modes, collapse, night theme passed")
    finally:
        (OUT/"logcat.txt").write_bytes(adb("logcat","-d","-t","2000"))
        capture("last-screen")
if __name__=="__main__":main()
