"""Concept diagrams for the Veto SMP rework design package (block-grid elevations + plans)."""
import sys
from PIL import Image, ImageDraw, ImageFont
OUT = sys.argv[1]
F = "/usr/share/fonts/opentype/inter/"
def font(sz, w="SemiBold"): return ImageFont.truetype(F + f"Inter-{w}.otf", sz)
MONO = lambda sz: ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf", sz)
NAVY=(11,42,74); DEEP=(9,24,44); ICE=(234,246,255); SKY=(79,195,247); GOLD=(255,213,79); ROYAL=(21,101,192); WHITE=(255,255,255); MUTED=(150,175,200)
C = {  # block colours
 "dark_oak":(66,43,20),"dark_oak_log":(52,38,20),"spruce":(114,84,48),"spruce_log":(58,37,16),"stripped_spruce":(140,110,66),
 "birch":(214,200,150),"paper":(236,228,206),"deepslate":(58,58,62),"deepslate_tiles":(44,44,48),"polished_deepslate":(72,72,73),
 "quartz":(236,230,224),"snow":(244,249,255),"gold":(246,208,62),"lantern":(250,190,90),"soul":(90,210,220),
 "bricks":(150,97,83),"stone_bricks":(122,121,122),"calcite":(223,224,220),"blue_ice":(110,160,250),"packed_ice":(141,180,250),
 "red":(150,35,32),"green":(46,86,52),"glass":(150,190,220),"copper":(192,107,79),"iron":(210,210,210),
 "grass":(110,160,70),"netherrack":(120,40,40),"magma":(190,80,20),"endstone":(218,224,162),"obsidian":(25,16,38),
 "path":(150,120,80),"gravel":(130,125,122),"air":None,"lightblue":(58,175,217),"wool_y":(249,198,40),"wool_w":(234,236,237),
}
def canvas(w,h,title,sub):
    im=Image.new("RGB",(w,h),DEEP); d=ImageDraw.Draw(im)
    d.rectangle([0,0,w,86],fill=NAVY); d.text((32,16),title,font=font(34,"Bold"),fill=WHITE); d.text((34,56),sub,font=font(17,"Medium"),fill=SKY)
    return im,d
def grid(d,ox,oy,s,rows,key):
    """rows: list of strings (top row first); key maps char->colour name"""
    for r,row in enumerate(rows):
        for c,ch in enumerate(row):
            col=C.get(key.get(ch,"air"))
            if col: d.rectangle([ox+c*s,oy+r*s,ox+c*s+s-1,oy+r*s+s-1],fill=col,outline=tuple(max(0,v-22) for v in col))
def label(d,x,y,t,col=ICE,sz=16,w="Medium"): d.text((x,y),t,font=font(sz,w),fill=col)
def note(d,x,y,lines,width=520,sz=16):
    for i,l in enumerate(lines): d.text((x,y+i*(sz+8)),l,font=font(sz,"Regular" if i else "SemiBold"),fill=ICE if i else GOLD)
def arrow(d,a,b,col=GOLD): d.line([a,b],fill=col,width=2); d.ellipse([b[0]-4,b[1]-4,b[0]+4,b[1]+4],fill=col)

# ---------------- 1. Leaderboards ----------------
def leaderboards():
    im,d=canvas(1600,900,"Hall of Fame: before vs proposed","Measured to the block. Text is sized to the panel, the panel is sized to the text.")
    s=22
    # BEFORE: 11 wide x 14 tall, blue ice face, 12-line holo 1 block above panel centre
    before=["  G  GG G  ","GGGGGGGGGGG"]+["QBBBBBBBBBQ"]*12+["Q   GIG   Q"]
    grid(d,80,190,s,before,{"G":"gold","Q":"quartz","B":"blue_ice","I":"iron"})
    label(d,80,140,"NOW (live, x84..112 z846)",GOLD,20,"Bold")
    for i in range(12): d.text((80+5*s-10,190+3*s+i*9),"#%d ----"%i if i>1 else ("TOP PLAYTIME" if i==0 else "this season"),font=font(7),fill=(40,60,120))
    note(d,80,560,["What's wrong",
      "· 9x12 face = 108 m² of flat blue ice; text block ~2x3",
      "· 12 lines of 7-px text: unreadable past ~6 blocks",
      "· gold 'crown' reads as random blocks, no frame depth",
      "· podium blocks sit in front of the text, unrelated",
      "· identical x3, no clue what each board is about"],600)
    # PROPOSED: 7 wide x 9 tall monument with dark face, framed, roof, item display above
    P=["   rrrrr   ",
       "  rrrrrrr  ",
       " LdddddddL ",
       " dSSSSSSSd ",
       " dKKKKKKKd ",
       " dKKKKKKKd ",
       " dKKKKKKKd ",
       " dKKKKKKKd ",
       " dKKKKKKKd ",
       " dSSSSSSSd ",
       " TdddddddT ",
       " TT  c  TT ",
       "PPPPPPPPPPP"]
    ox,oy=880,250
    grid(d,ox,oy,s,P,{"r":"dark_oak","L":"lantern","d":"dark_oak_log","S":"stripped_spruce","K":"deepslate_tiles","T":"spruce","c":"copper","P":"path"})
    label(d,ox,140,"PROPOSED: one monument per board",GOLD,20,"Bold")
    # floating item above
    d.ellipse([ox+4.5*s-14,oy-80,ox+4.5*s+36,oy-30],outline=SKY,width=2); cx,cy=ox+4.5*s+11,oy-55; d.ellipse([cx-14,cy-14,cx+14,cy+14],fill=GOLD,outline=(120,90,20),width=2); d.line([cx,cy,cx,cy-10],fill=NAVY,width=2); d.line([cx,cy,cx+7,cy],fill=NAVY,width=2)
    label(d,ox+6.5*s+20,oy-74,"ItemDisplay: clock (playtime) / sword (fighters) / gold coin (richest)",SKY,14)
    label(d,ox+6.5*s+20,oy-54,"spins 1 turn / 8 s via interpolation, 1 task for all three",SKY,14)
    # text on face
    tx=ox+2*s+4; ty=oy+4*s+4
    d.text((tx,ty),"TOP PLAYTIME",font=font(15,"Bold"),fill=(130,210,255))
    for i,(n,v) in enumerate([("Nulyx","41h"),("Frost","38h"),("Pip","22h"),("Biscuit","19h"),("Polly","11h")]):
        col=[GOLD,(220,220,220),(215,160,120),WHITE,WHITE][i]
        d.text((tx,ty+24+i*19),f"{i+1}  {n}",font=font(14,"SemiBold"),fill=col); d.text((tx+5*s-8,ty+24+i*19),v,font=font(14,"Medium"),fill=MUTED)
    arrow(d,(ox+9*s,oy+6*s),(ox+12*s+10,oy+6*s))
    note(d,ox+12*s+20,oy+4*s,["TextDisplay on the face",
      "· 5x5 text area, 6 lines (title + top 5)",
      "· scale 0.9, line width 200 px, no bg,",
      "  0.02 blk in front of the tiles",
      "· shadow on, brightness locked 15",
      "· updates every 60 s, not per tick"],420,15)
    note(d,880,600,["Why it works",
      "· 7 wide x 10 tall incl. roof: human-scale, readable at 8-10 blocks",
      "· dark deepslate face = contrast for white/gold text at midnight",
      "· frame depth: log posts stand 1 block proud, spruce trim, little roof with lantern",
      "· #1 player's head as a small ItemDisplay on the copper plaque below",
      "· three monuments in an arc facing the square, 4 blocks apart, path between"],700,16)
    im.save(OUT+"/leaderboards.png")

# ---------------- 2. Notice board ----------------
def notice():
    im,d=canvas(1600,860,"Town notice board: before vs proposed","A physical board with pinned sheets. Every line of text sits ON a sheet.")
    s=22
    before=["LddddddddddddL"]+["dPPPPPPPPPPPPd"]*7
    before[2]="dPWWPPRRPWWPPd"; before[3]="dPWWPPRRPWWPPd"; before[5]="dPPYYPPWWPPBBd"; before[6]="dPPYYPPWWPPBBd"
    grid(d,80,190,s,before,{"L":"lantern","d":"dark_oak_log","P":"dark_oak","W":"wool_w","R":"red","Y":"wool_y","B":"lightblue"})
    label(d,80,140,"NOW (live, x7 z846)",GOLD,20,"Bold")
    d.text((80+3*s,190+2*s),"%vetocore_mayor%   (raw text)",font=font(13,"SemiBold"),fill=(255,140,140))
    note(d,80,430,["What's wrong",
      "· wool squares are random colour blobs, not 'notices'",
      "· one 6-line hologram floats in front, crosses the wool",
      "· placeholders show raw (%vetocore_mayor%): the Pi runs",
      "  VetoCore 0.11, the mayor system needs 0.12",
      "· no hierarchy: mayor, election and rule all look equal"],640)
    P=["    rrrrrrrrrrrr    ",
       "   rrrrrrrrrrrrrr   ",
       "  L dddddddddddd L  ",
       "    dKKKKKKKKKKd    ",
       "    dKppppKqqqKd    ",
       "    dKppppKqqqKd    ",
       "    dKppppKqqqKd    ",
       "    dKppppKKKKKd    ",
       "    dKKKKKKoooKd    ",
       "    dKKKKKKoooKd    ",
       "    dddddddddddd    ",
       "    T          T    ",
       "PPPPPPPPPPPPPPPPPPPP"]
    ox,oy=840,200
    grid(d,ox,oy,s,P,{"r":"spruce","L":"lantern","d":"dark_oak_log","K":"spruce","p":"paper","q":"birch","o":"paper","T":"dark_oak_log","P":"path"})
    label(d,ox,140,"PROPOSED: 12 x 8 cork-style board, 3 sheets",GOLD,20,"Bold")
    def sheet(cx,cy,lines):
        for i,(t,c,z) in enumerate(lines): d.text((cx,cy+i*(z+4)),t,font=font(z,"Bold" if i==0 else "SemiBold"),fill=c)
    sheet(ox+6*s+3,oy+4*s+4,[("THE MAYOR",(120,60,20),12),("Whiskers",NAVY,14),("2 vetoes left",(90,90,90),10),("since 1 Dec",(90,90,90),10)])
    sheet(ox+11*s+3,oy+4*s+4,[("THIS WEEK",(150,30,30),10),("No regen",NAVY,10),("veto: Thu",(90,90,90),9)])
    sheet(ox+11*s+3,oy+8*s+4,[("ELECTION",ROYAL,10),("in 14 days",NAVY,10)])
    note(d,840,520,["Design",
      "· hand-placed sheets: big (4x4) = mayor, two small (3x3) = rule + election",
      "· each sheet gets its own TextDisplay, 0.02 blk off the paper, dark text on paper",
      "  (no floating background box; line width fitted to the sheet)",
      "· red 'thread' between sheets = chain/string block displays",
      "· roof + 2 lanterns light it at midnight; bench in front, path leads in",
      "· right-click any sheet (Interaction entity) = opens /mayor menu"],720,16)
    im.save(OUT+"/notice-board.png")

# ---------------- 3. Navigation plinths ----------------
def navigation():
    im,d=canvas(1600,900,"Navigation: three options","Today: 3 water arches in a grey strip 86 blocks east of spawn. Warps all point at spawn (bug).")
    s=18
    # A plinths
    A=["   I   ","  III  ","       ","  sLs  ","  sKs  ","  sKs  "," sssss ","PPPPPPP"]
    for i,(nm,blk,col) in enumerate([("THE WILD","grass",(124,179,66)),("THE NETHER","magma",(255,82,82)),("THE END","endstone",(179,157,219))]):
        ox=90+i*170; oy=240
        grid(d,ox,oy,s,A,{"I":blk,"s":"stone_bricks","L":"lantern","K":"polished_deepslate","P":"path"})
        label(d,ox+10,oy+9*s,nm,col,14,"Bold")
    label(d,90,150,"A  Destination plinths at the square  (recommended)",GOLD,20,"Bold")
    note(d,90,430,["How it works",
      "· 3 waist-high plinths on the square's east side, 20 blocks from spawn",
      "· floating BlockDisplay of the destination (grass / magma / end stone),",
      "  slow bob + spin; the End one is cracked ice until the End opens",
      "· step on the pressure ring or click: 3 s channel, particles, sound, tp",
      "· far-east portal strip becomes the Wild Gate path + photo spot"],520,15)
    # B arches redesigned
    B=["  ddddddd  "," dd     dd ","dd  sss  dd","d  s   s  d","d s     s d","d s     s d","d s     s d","dds     sdd","PPPPPPPPPPP"]
    grid(d,700,200,s,B,{"d":"stone_bricks","s":"packed_ice","P":"path"})
    label(d,690,150,"B  Rebuilt gates (keep location)",GOLD,20,"Bold")
    note(d,700,430,["· one grand 11-wide stone-and-ice gate per world,",
      "  real depth (3 blocks), keystone with the world's block",
      "· keeps the 86-block walk: more 'journey', less convenient",
      "· most block work, same function"],420,15)
    # C menu
    d.rounded_rectangle([1180,210,1500,400],14,fill=NAVY,outline=SKY,width=2)
    label(d,1200,225,"/travel  menu (pack-drawn)",SKY,16,"Bold")
    for i,t in enumerate(["•  The Wild   random tp","•  The Nether","•  The End   locked","•  Mayor's Mansion","•  Market"]):
        label(d,1205,262+i*26,t,ICE,15)
    label(d,1170,150,"C  No physical portals",GOLD,20,"Bold")
    note(d,1180,430,["· compass item / NPC opens a menu",
      "· cheapest, but the hub loses",
      "  landmarks and 'where do I go?' cues"],380,15)
    note(d,90,700,["Fixes needed whatever you pick",
      "· all 10 Essentials warps were saved at spawn (the setup ran over RCON, so the teleports did nothing) → re-save from real coordinates",
      "· nether portal runs 'tpr world_nether' the Pi world uses the 26.x dimensions/ layout → test the tp lands in the Nether",
      "· AdvancedPortals is installed but unused (VetoCore /hubportal does the work) → remove it"],1400,16)
    im.save(OUT+"/navigation.png")

# ---------------- 4. AFK gift factory plan ----------------
def factory():
    im,d=canvas(1600,980,"Santa's gift factory (AFK area): floor plan","~41 x 27 blocks, two storeys. The line moves; the players sit and watch it.")
    s=24; ox,oy=80,150; W,H=41,27
    def rect(x0,y0,x1,y1,col,txt=None,tc=NAVY):
        d.rectangle([ox+x0*s,oy+y0*s,ox+x1*s-1,oy+y1*s-1],fill=col,outline=DEEP)
        if txt:
            for i,t in enumerate(txt.split("\n")): d.text((ox+x0*s+6,oy+y0*s+5+i*18),t,font=font(14,"Bold" if i==0 else "Medium"),fill=tc)
    rect(0,0,W,H,(102,79,47))
    rect(1,1,W-1,H-1,(196,170,120))
    rect(1,1,12,10,(214,200,150),"1 TOY BENCHES\n6 elves hammering\n(NPC arm swing)")
    rect(14,1,27,8,(220,190,150),"2 PAINT + WRAP\nboxes change colour\nat each station")
    rect(29,1,40,10,(200,160,110),"3 SORTING\nchutes by colour\n(item displays drop)")
    rect(29,12,40,26,(170,120,80),"4 SLEIGH BAY\npresents stack up;\nevery 10 min the sleigh\nleaves (6 s animation)\nand comes back empty",WHITE)
    rect(1,12,12,26,(150,40,35),"5 FIRESIDE LOUNGE\nAFK seating, 14 seats\nfacing the line\nreal fireplace +\nchimney smoke",WHITE)
    rect(14,17,27,26,(110,80,50),"6 SANTA'S OFFICE\n(mezzanine above)\nnaughty/nice list =\nAFK leaderboard",WHITE)
    # conveyor path
    path=[(6,10.5),(6,11.5),(20.5,11.5),(20.5,9),(34.5,11),(34.5,13)]
    pts=[(ox+x*s,oy+y*s) for x,y in path]
    d.line(pts,fill=GOLD,width=8); 
    for p in pts[1:]: d.ellipse([p[0]-6,p[1]-6,p[0]+6,p[1]+6],fill=GOLD)
    label(d,ox+8*s,oy+11.6*s,"conveyor: dark oak trapdoors + item displays sliding (interpolated)",(60,30,10),14,"Bold")
    d.rectangle([ox+18*s,oy+H*s-6,ox+23*s,oy+H*s+4],fill=SKY); label(d,ox+18*s,oy+H*s+8,"entrance from the square",SKY,14)
    note(d,1100,150,["How it stays alive and cheap",
      "· ~40 ItemDisplays on a loop, all moved by ONE",
      "  VetoCore task every 10 ticks with 10-tick",
      "  interpolation (looks smooth, 2 updates/s)",
      "· runs only while a player is within 48 blocks",
      "· entities tagged 'veto:factory', removed on",
      "  disable and re-spawned on enable (no dupes",
      "  after chunk unload or restart)",
      "· light snow outside the windows only, no",
      "  particles indoors except chimney smoke",
      "",
      "Optional AFK reward (your call)",
      "· 1 'Nice List' point per 15 min seated,",
      "  capped, no money (stops AFK farms)"],460,16)
    im.save(OUT+"/afk-factory.png")

# ---------------- 5. Mansion plans ----------------
def mansion():
    im,d=canvas(1600,1000,"Mayor's House: proposed floor plans","Footprint stays 61 x 37 (no world-wide rebuild). Fewer, better rooms; every room has a job.")
    s=7
    floors=[("GROUND",[(0,0,61,8,"Entrance + porch, speech balcony above",(150,150,160)),
                       (0,8,20,37,"Living room\nfireplace wall (5 wide)\nsofas in a U",(150,40,35)),
                       (20,8,41,24,"Grand hall\ndouble stair",(170,160,140)),
                       (20,24,41,37,"Mayor's office\ndesk, flags, vault hatch",(21,101,192)),
                       (41,8,61,22,"Bar\nback shelves, 8 stools",(110,70,40)),
                       (41,22,61,37,"Kitchen + dining\n10-seat table",(200,170,110))]),
            ("FIRST",[(0,0,24,20,"Council chamber\n14-seat table, map wall\n(voting booths)",(46,86,52)),
                      (0,20,24,37,"Library\nreading nook",(110,80,50)),
                      (24,0,37,37,"Gallery landing\nHall of Mayors\n(past mayors' heads)",(170,160,140)),
                      (37,0,61,37,"Ballroom\nchandelier, stage\nevents + speeches",(120,100,160))]),
            ("TOP",[(0,0,26,37,"Master suite\nbed, fireplace,\nensuite bath",(150,40,35)),
                    (26,0,35,37,"Landing\nclock-room ladder",(170,160,140)),
                    (35,0,61,16,"Guest rooms x2\nshared bath",(200,170,110)),
                    (35,16,61,37,"Games room\nhot tub on the roof\nterrace",(79,163,217))])]
    for i,(nm,rooms) in enumerate(floors):
        ox=60+i*510; oy=170
        label(d,ox,oy-40,nm+" FLOOR",GOLD,20,"Bold")
        for (x0,z0,x1,z1,t,col) in rooms:
            d.rectangle([ox+x0*s,oy+z0*s,ox+x1*s,oy+z1*s],fill=col,outline=ICE,width=2)
            for j,line in enumerate(t.split("\n")): d.text((ox+x0*s+5,oy+z0*s+4+j*16),line,font=font(12,"Bold" if j==0 else "Medium"),fill=WHITE)
        label(d,ox,oy+37*s+8,"↓ south = the square",MUTED,13)
    note(d,60,520,["Exterior fixes (the part every player sees)",
      "· break the 61-block flat front into 3 bays: centre pavilion steps forward 3 blocks with its own gable; wings set back",
      "· vary windows: tall arched on ground, paired on first, dormers in the roof instead of one flat roof plane",
      "· 2 real chimney stacks (3x3 brick, stone cap, built INTO the roof ridge); hidden campfire under a grate = smoke visible from the square",
      "· clock tower: 7x7 dial in calcite with 12 hour marks, two BlockDisplay hands that move with Amman time (1 update/min)",
      "· remove the 4 long red wool stripes; replace with 2 hanging banners per bay + garland over the doors",
      "· porch, steps, lamp posts, hedges and snow-covered planters tie the base into the square; no bare deepslate apron",
      "",
      "Interior rules",
      "· furniture in groups at real scale (sofa = stairs+trapdoor arms, table = 2-high slabs), 2-block walkways",
      "· lighting from lamps/chandeliers, not lanterns on a grid; one focal point per room",
      "· reuse PR #31's good pieces (chandelier, library, hot tub); drop the food court, banquet rows and 4 guest rooms"],1480,16)
    im.save(OUT+"/mansion-plans.png")

# ---------------- 6. Hub plan overlay ----------------
def hub(base):
    b=Image.open(base).convert("RGB").resize((780,780))
    im,d=canvas(1600,900,"Mayor's Square: keep it, fix it","Map = current generator (spawn/build_xmas_hub.py). Numbers = proposed changes.")
    im.paste(b,(40,105)); d=ImageDraw.Draw(im)
    pins=[(1,700,390,"Plinths replace far-east portals (A)"),(2,610,230,"Hall of Fame → 3 monuments"),(3,180,230,"Notice board rebuilt"),
          (4,390,110,"Mansion exterior + interiors"),(5,690,170,"AFK gift factory (new, NE corner)"),(6,390,560,"Plaza: warm path colours, benches"),
          (7,40,40,"Edges: terrace into the cliff, no sheer wall"),(8,390,390,"Tree stays the focal point")]
    for n,x,y,t in pins:
        d.ellipse([40+x-15,105+y-15,40+x+15,105+y+15],fill=GOLD,outline=NAVY,width=3); d.text((40+x-6,105+y-11),str(n),font=font(18,"Bold"),fill=NAVY)
    note(d,860,120,["Recommendation: Mayor's Square stays",
      "· Frozen Rotunda was replaced by it on the Pi world",
      "  (same spot, 44,94,919). It has the mayor at its",
      "  centre, which is the server's whole idea.",
      "· The layout is right: tree focal point, mansion",
      "  behind, ring plaza. What fails is detail + finish.",
      "",
      "1  plinths 20 blocks from spawn, not 86",
      "2  leaderboard monuments (see leaderboards.png)",
      "3  notice board with sheets (notice-board.png)",
      "4  mansion: bays, chimneys, real clock",
      "5  Santa's gift factory (AFK) in the empty NE corner",
      "6  plaza rings: grey-on-grey → spruce/path/calcite",
      "7  the paste cut a flat stone cliff: terrace it",
      "   with stepped spruce + snow + boulders",
      "8  weather: clear sky + light snow (not 'rain' lock)",
      "·  pets moved 3+ blocks away from guides",
      "·  9 NPCs get proper skins (elves, carolers...)"],700,17)
    im.save(OUT+"/hub-plan.png")

leaderboards(); notice(); navigation(); factory(); mansion(); hub(sys.argv[2])
print("ok")
