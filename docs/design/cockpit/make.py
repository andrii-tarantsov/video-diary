import math, random
W,H=390,844
CY,OR,WH,DK='#2ee6e6','#ffab2e','#eaf6ff','#07101d'
def T(x,y,s,size=13,fill=WH,anchor='start',weight='normal'):
    s=s.replace('&','&amp;').replace('<','&lt;').replace('>','&gt;')
    return f'<text x="{x}" y="{y}" font-family="Menlo" font-size="{size}" fill="{fill}" text-anchor="{anchor}" font-weight="{weight}">{s}</text>'
def R(x,y,w,h,fill='none',stroke='none',sw=1,rx=0,op=1):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}" opacity="{op}"/>'
def P(d,fill='none',stroke='none',sw=1,op=1):
    return f'<path d="{d}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}" opacity="{op}" stroke-linecap="round" stroke-linejoin="round"/>'
def C(x,y,r,fill='none',stroke='none',sw=1,op=1):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}" opacity="{op}"/>'
def glow(d,color=CY,w=1.5):
    return P(d,stroke=color,sw=w+6,op=.10)+P(d,stroke=color,sw=w+2.5,op=.22)+P(d,stroke=color,sw=w)
def cut(x,y,w,h,c=10):
    return f'M{x+c} {y}H{x+w-c}L{x+w} {y+c}V{y+h-c}L{x+w-c} {y+h}H{x+c}L{x} {y+h-c}V{y+c}Z'
DEFS='''<defs>
<linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0b1a30"/><stop offset="1" stop-color="#04080f"/></linearGradient>
<radialGradient id="core"><stop offset="0" stop-color="#02040a"/><stop offset=".18" stop-color="#bfefff" stop-opacity=".85"/><stop offset=".55" stop-color="#2b7fb8" stop-opacity=".35"/><stop offset="1" stop-color="#2b7fb8" stop-opacity="0"/></radialGradient>
<radialGradient id="planet" cx=".5" cy=".05" r=".75"><stop offset="0" stop-color="#cfe9ff"/><stop offset=".25" stop-color="#4f8fc4"/><stop offset="1" stop-color="#06142a"/></radialGradient>
<linearGradient id="hull" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#28323f"/><stop offset="1" stop-color="#0c1118"/></linearGradient>
</defs>'''
def stars(n,seed,y0=0,y1=H):
    r=random.Random(seed)
    return ''.join(C(r.uniform(0,W),r.uniform(y0,y1),r.choice([.6,.8,1,1.5]),fill=WH,op=r.uniform(.2,.8)) for _ in range(n))
def warp(cx,cy,seed):
    r=random.Random(seed); o=C(cx,cy,230,fill='url(#core)')
    for i in range(150):
        a=r.uniform(0,2*math.pi); d=r.uniform(70,460); l=r.uniform(20,120)
        col=r.choice(['#8fdcff','#8fdcff','#ffffff','#ffb060'])
        o+=P(f'M{cx+d*math.cos(a)} {cy+d*math.sin(a)}L{cx+(d+l)*math.cos(a)} {cy+(d+l)*math.sin(a)}',stroke=col,sw=r.choice([.8,1.2,2]),op=r.uniform(.15,.6))
    for k in range(4):
        pts=[]
        for i in range(60):
            t=i/59; a=k*math.pi/2+t*4.2; d=14+t*140
            pts.append(f'{cx+d*math.cos(a):.1f} {cy+d*math.sin(a)*.8:.1f}')
        o+=P('M'+'L'.join(pts),stroke='#aee8ff' if k%2==0 else '#ffc078',sw=7,op=.18)
    return o
def planet(y):
    return (f'<ellipse cx="{W/2+40}" cy="{y+420}" rx="520" ry="420" fill="url(#planet)"/>'
            +P(f'M-60 {y+75}Q{W/2+40} {y-78} {W+120} {y+75}',stroke='#9fd8ff',sw=10,op=.25))
def window():
    o =P('M0 0H390V70L300 46H90L0 70Z',fill='url(#hull)',stroke='#3c4c60')
    o+=P('M0 70L22 120V640L0 700Z',fill='url(#hull)',stroke='#3c4c60')
    o+=P('M390 70L368 120V640L390 700Z',fill='url(#hull)',stroke='#3c4c60')
    for x,y in [(8,150),(382,150),(8,600),(382,600)]:
        o+=C(x,y,2.5,fill=OR)
    return o
def status(): return T(24,30,'20:48',13,WH)+T(366,30,'▮▮▮ 86%',11,WH,'end')
def header(title,y=62):
    o=glow(f'M20 {y}H{195-len(title)*5-10}',w=1)+glow(f'M{195+len(title)*5+10} {y}H370',w=1)
    return o+T(195,y+5,title,15,CY,'middle','bold')
def tools(y=92):
    o=''
    for i,l in enumerate(['DATE','SETUP','HELP']):
        x=232+i*47; o+=P(cut(x,y-14,42,22,6),fill=DK,stroke='#3f6a85')+T(x+21,y+1,l,9,CY,'middle')
    return o
def console(active):
    o=P('M0 742L40 718H128L150 700H240L262 718H350L390 742V844H0Z',fill='url(#hull)',stroke='#4a5d75',sw=1.5)
    for i,(x,l) in enumerate([(14,'TAGS'),(90,'CALENDAR'),(226,'FOLDERS')]):
        w=72 if i<2 else 72; on=l==active
        o+=P(cut(x,752,w,42,8),fill='#0d4e5c' if on else DK,stroke=CY if on else '#3f566e',sw=1.5)
        o+=T(x+w/2,777,l,10,WH if on else '#8fb3cc','middle','bold')
        o+=R(x+w/2-10,800,20,4,fill=CY if on else '#2a3a4c',rx=2)
    o+=C(345,772,32,fill='#3a0d12',stroke=OR,sw=2)+C(345,772,19,fill='#ff4b4b')+T(345,822,'REC',10,OR,'middle','bold')
    r=random.Random(5)
    for i in range(22):
        o+=R(20+i*12,830,6,4,fill=r.choice([CY,OR,'#2a3a4c','#2a3a4c']),op=.8)
    return o
def thumb(x,y,w,h,seed,label,dur,stripe):
    r=random.Random(seed); a,b=r.choice([('#3b6b8f','#132436'),('#8f6a45','#2a1b12'),('#4d8a72','#10261f'),('#6a5b93','#181230'),('#8a4a5c','#2b1018')])
    o=P(cut(x,y,w,h,12),fill=b)+C(x+w*.5,y+h*.42,w*.18,fill=a)+P(f'M{x+w*.16} {y+h*.8}Q{x+w*.5} {y+h*.4} {x+w*.84} {y+h*.8}Z',fill=a)
    o+=glow(cut(x,y,w,h,12),CY,1)
    o+=R(x+w-37,y+7,31,15,fill='#000',op=.6,rx=3)+T(x+w-21.5,y+18,dur,9,WH,'middle')
    o+=T(x+8,y+h-13,label,9,WH)+R(x+8,y+h-8,w-16,3,fill=stripe,rx=1.5)
    return o
def tag(x,y,s,color,size=13,op=1,sel=False):
    w=len(s)*size*.61+30; h=size+14
    d=cut(x-w/2,y-h/2,w,h,7)
    return (f'<g opacity="{op}">'+(glow(d,color,1.5) if sel else '')+P(d,fill=color if sel else DK,stroke=color,sw=1.3)
            +C(x-w/2+11,y,3.2,fill=DK if sel else color)+T(x+5,y+size*.36,s,size,DK if sel else WH,'middle','bold' if sel else 'normal')+'</g>')
def doc(body): return f'<svg xmlns="http://www.w3.org/2000/svg" width="780" height="1688" viewBox="0 0 {W} {H}">{DEFS}{R(0,0,W,H,fill="url(#bg)")}{body}</svg>'

# 1 tags
o=warp(195,380,3)+window()+status()+header('VIDEO DIARY')+tools()
for rx,ry,rot in [(165,70,-18),(150,150,0),(120,215,24)]:
    o+=f'<ellipse cx="195" cy="380" rx="{rx}" ry="{ry}" transform="rotate({rot} 195 380)" fill="none" stroke="{CY}" stroke-width="1" opacity=".35" stroke-dasharray="3 6"/>'
o+=tag(95,215,'travel','#c792ea',11,.7)+tag(300,205,'ideas','#7fd6ff',11,.7)+tag(70,420,'health','#4be08a',12,.8)+tag(315,455,'dreams','#8aa8ff',11,.7)
o+=tag(130,285,'family','#ff6f91',16)+tag(268,325,'work',CY,19,1,True)+tag(150,400,'kids',OR,18,1,True)+tag(255,500,'garden','#b4e05a',14)+tag(110,520,'music','#ffd15c',12,.85)+tag(225,575,'sport','#ff8a5c',11,.7)
o+=P(cut(60,636,270,44,12),fill='#0d4e5c',stroke=CY,sw=1.5)+T(195,663,'▶ SHOW 14 VIDEOS',14,WH,'middle','bold')
open(f'{__import__("sys").argv[1]}/1-tags.svg','w').write(doc(o+console('TAGS')))
# 2 calendar
o=stars(160,8)+planet(470)+window()+status()+header('LOG · CALENDAR')+tools()
def prompt(y,s,right):
    return glow(f'M38 {y-5}H30Q26 {y-5} 26 {y}V{y+10}H36',w=1.2)+T(44,y,f'[ {s} ]',12,CY,weight='bold')+glow(f'M{44+len(s)*7.3+34} {y-4}H{330-len(right)*7}',w=1)+T(364,y,right,11,OR,'end')
o+=prompt(130,'DECEMBER 2026','22 videos')+T(44,154,'21 – 27 Dec',11,'#9fc3dd')
for i,(l,d,s) in enumerate([('22 Dec 20:46','0:16',CY),('22 Dec 08:10','1:04','#ff6f91'),('21 Dec 19:32','2:31',OR)]):
    o+=thumb(28+i*114,164,106,140,i+1,l,d,s)
o+=T(44,336,'14 – 20 Dec',11,'#9fc3dd')
for i,(l,d,s) in enumerate([('19 Dec 21:05','0:48','#b4e05a'),('18 Dec 13:40','1:22',CY),('17 Dec 07:55','0:33',OR),('16 Dec 22:14','3:02','#ff6f91'),('15 Dec 18:20','0:59','#ffd15c')]):
    o+=thumb(28+(i%3)*114,346+(i//3)*150,106,140,i+7,l,d,s)
open(f'{__import__("sys").argv[1]}/2-calendar.svg','w').write(doc(o+console('CALENDAR')))
# 3 folders
o=warp(195,330,11)+R(0,0,W,H,fill=DK,op=.45)+window()+status()+header('FOLDERS [1/8]')+tools()
o+=T(32,122,'sort: [BY NUMBER]  A–Z',11,'#9fc3dd')
o+=R(28,134,334,556,fill=DK,op=.55)+glow(cut(28,134,334,556,4),'#7fd6ff',1)+P(cut(32,138,326,548,3),stroke='#7fd6ff',sw=1,op=.7)
def row(y,i,name,n,open_=False,sel=False):
    s=R(36,y-19,318,30,fill='#12a9d6') if sel else ''
    return s+T(44,y,('> ' if sel else '  ')+f'[{i}]',13,DK if sel else OR,weight='bold')+T(100,y,name,14,DK if sel else WH,weight='bold' if sel else 'normal')+T(346,y,f'{n:>3}  '+('▲' if open_ else '▼'),13,DK if sel else WH,'end')
o+=row(166,0,'work',31)+row(202,1,'kids',24,True,True)
for i,(l,d) in enumerate([('22 Dec 08:10','1:04'),('19 Dec 21:05','0:48'),('17 Dec 07:55','0:33')]):
    o+=thumb(44+i*103,226,96,126,i+20,l,d,OR)
for k,(name,n) in enumerate([('family',19),('health',12),('garden',9),('music',7),('travel',5),('ideas',3)]):
    o+=row(388+k*38,k+2,name,n)
o+=P('M36 632H354',stroke='#7fd6ff')+T(195,663,'tap: open / close',12,WH,'middle','bold')
open(f'{__import__("sys").argv[1]}/3-folders.svg','w').write(doc(o+console('FOLDERS')))
# 4 record
o=R(0,0,W,H,fill='#101c2c')+stars(40,2,60,300)
o+=R(0,0,W,H,fill='#24384f',op=.5)+C(195,330,86,fill='#6d87a0')+P('M50 700Q80 450 195 450Q310 450 340 700Z',fill='#6d87a0')+T(195,336,'camera',12,DK,'middle')
o+=window()+status()
o+=glow('M40 110V88H74M350 110V88H316M40 640V662H74M350 640V662H316',w=2)
o+=P(cut(136,78,118,30,8),fill=DK,stroke='#ff4b4b',sw=1.5)+C(154,93,5,fill='#ff4b4b')+T(206,98,'REC 00:12',13,WH,'middle','bold')
o+=glow('M165 375H185M205 375H225M195 345V365M195 385V405',w=1)
o+=T(44,630,'38.72 N  9.14 W',11,CY)+T(346,630,'FRONT CAM',11,CY,'end')
o+=P('M0 700L60 668H330L390 700V844H0Z',fill='url(#hull)',stroke='#4a5d75',sw=1.5)
for x,l in [(80,'PAUSE'),(310,'CAMERA')]:
    o+=C(x,752,31,fill=DK,stroke=CY,sw=1.5)+T(x,806,l,10,'#9fc3dd','middle','bold')
o+=R(71,740,6,24,fill=WH)+R(83,740,6,24,fill=WH)+P('M296 746Q310 728 324 746M324 746L324 736M324 746L314 746M324 758Q310 776 296 758M296 758L296 768M296 758L306 758',stroke=WH,sw=2.5)
o+=C(195,752,46,fill='#3a0d12',stroke=OR,sw=2.5)+C(195,752,58,stroke=OR,op=.3)+R(178,735,34,34,fill='#ff4b4b',rx=5)+T(195,826,'STOP',11,OR,'middle','bold')
open(f'{__import__("sys").argv[1]}/4-record.svg','w').write(doc(o))
