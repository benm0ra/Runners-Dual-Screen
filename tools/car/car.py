"""Draws the garage and the car behind the menu. An original car, not any real model.
Needs Blender's Python package:  pip install bpy
python car.py OUT.png [alpha|prologue] [lit|dark] [width] [samples] [garage|icon]"""
import sys, math, bpy, bmesh
from mathutils import Vector
OUT, KIND, LIT, W, S, VIEW = (sys.argv[1:] + ["/tmp/car/a.png", "alpha", "lit", "640", "24", "garage"][len(sys.argv) - 1:])
LIT = LIT == "lit"; W, S = int(W), int(S); ALPHA = KIND == "alpha"
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene

def mat(name, color, rough=.5, metal=0, coat=0, emit=0, trans=0):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Base Color"].default_value = (*color, 1); b.inputs["Roughness"].default_value = rough; b.inputs["Metallic"].default_value = metal
    b.inputs["Coat Weight"].default_value = coat; b.inputs["Coat Roughness"].default_value = .03
    if emit: b.inputs["Emission Color"].default_value = (*color, 1); b.inputs["Emission Strength"].default_value = emit
    return m
paint = mat("paint", (.30, .004, .006) if ALPHA else (.42, .45, .44), .28, .75, 1)
black = mat("black", (.006, .007, .007), .45); gloss = mat("gloss", (.004, .005, .005), .08, 0, 1)
hole = mat("hole", (.0008, .0008, .0008), 1); glass = mat("glass", (.004, .008, .007), .03, 0, 1); rubber = mat("rubber", (.008, .008, .008), .75)
rim = mat("rim", (.75, .76, .74) if ALPHA else (.35, .22, .08), .16, 1); disc = mat("disc", (.25, .25, .25), .35, 1); caliper = mat("caliper", (.6, .02, .01), .4)
head = mat("head", (1, .93, .78) if LIT else (.05, .05, .045), .12, emit=26 if LIT else 0); marker = mat("marker", (1, .28, .02) if LIT else (.3, .07, .01), .3, emit=7 if LIT else 0)

def obj(name, verts, faces, m, smooth=True, sub=0, bevel=0, mirror=False):
    me = bpy.data.meshes.new(name); me.from_pydata(verts, [], faces); me.update()
    o = bpy.data.objects.new(name, me); sc.collection.objects.link(o)
    for x in (m if isinstance(m, list) else [m]): me.materials.append(x)
    if mirror:
        k = o.modifiers.new("m", "MIRROR"); k.use_axis = (False, True, False); k.use_clip = True; k.merge_threshold = .002
    if bevel:
        k = o.modifiers.new("b", "BEVEL"); k.width = bevel; k.segments = 3; k.limit_method = "ANGLE"; k.angle_limit = math.radians(25)
    if sub:
        k = o.modifiers.new("s", "SUBSURF"); k.levels = k.render_levels = sub
    if smooth:
        for p in me.polygons: p.use_smooth = True
    return o
def box(name, a, b, m, bevel=.006, mirror=False):
    (x0, y0, z0), (x1, y1, z1) = a, b
    return obj(name, [(x0,y0,z0),(x1,y0,z0),(x1,y1,z0),(x0,y1,z0),(x0,y0,z1),(x1,y0,z1),(x1,y1,z1),(x0,y1,z1)],
               [(0,3,2,1),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)], m, False, 0, bevel, mirror)
def loft(name, rows, m, sub=2, crease=(), close=True):
    n = len(rows[0]); v = [p for r in rows for p in r]
    f = [(i*n+j, i*n+j+1, (i+1)*n+j+1, (i+1)*n+j) for i in range(len(rows)-1) for j in range(n-1)]
    if close: f += [tuple(range(n))[::-1], tuple((len(rows)-1)*n + j for j in range(n))]
    o = obj(name, v, f, m, True, 0, 0, True)
    me = o.data; at = me.attributes.new("crease_edge", "FLOAT", "EDGE")
    for e in me.edges:
        a, b = sorted(e.vertices)
        if b - a == n and a % n in crease: at.data[e.index].value = crease[a % n]
        elif b - a < n and (a < n or a >= (len(rows)-1)*n): at.data[e.index].value = .55
    if sub: k = o.modifiers.new("s", "SUBSURF"); k.levels = k.render_levels = sub
    return o

# ---- lower body: stations from nose to tail, half a section each
AX = (.93, 3.47); R = .335
def section(x, w, zb, zs, zt, tuck=.0):
    return [(x, 0, zb), (x, w*.80, zb), (x, w*.965, zb+.03), (x, w*.985, zb+(zs-zb)*.45), (x, w, zs-.05), (x, w*.965, zs), (x, w*.72, zt), (x, w*.36, zt+.012), (x, 0, zt+.018)]
ST = [(0.00,.70,.20,.47,.50),(.05,.80,.17,.52,.555),(.28,.885,.15,.60,.635),(.62,.93,.14,.735,.705),(.93,.955,.14,.785,.745),(1.30,.925,.14,.765,.775),(1.75,.885,.14,.745,.80),
      (2.35,.885,.14,.765,.81),(2.90,.915,.14,.80,.83),(3.30,.965,.15,.862,.86),(3.60,.975,.16,.880,.88),(4.02,.945,.20,.875,.895),(4.32,.89,.25,.875,.915),(4.42,.84,.30,.84,.88)]
body = loft("body", [section(*s) for s in ST], paint, 3, {2: .6, 5: .75, 6: .25})
def cut(o, c):
    k = o.modifiers.new("cut", "BOOLEAN"); k.operation = "DIFFERENCE"; k.object = c; k.solver = "EXACT"; c.hide_render = True; c.hide_viewport = False
for ax in AX:
    bpy.ops.mesh.primitive_cylinder_add(vertices=72, radius=R+.052, depth=.62, location=(ax, 0, R), rotation=(math.pi/2, 0, 0)); a = bpy.context.object
    for y in (-.80, .80):
        c = a.copy(); c.data = a.data.copy(); c.location.y = y; sc.collection.objects.link(c); cut(body, c)
    a.hide_render = True
box("tub", (.35, -.70, .17), (4.1, .70, .60), black)

# ---- box flares, bolted on
for ax, wide, tall in ((AX[0], .985, .018), (AX[1], 1.03, .030)):
    for side in (-1, 1):
        v, f = [], []; N = 34
        for i in range(N+1):
            t = math.radians(-8 + 196*i/N); c, s = math.cos(t), math.sin(t)
            for r, y in ((R+.045, wide-.17), (R+.045, wide), (R+.070, wide+.010), (R+.070+tall, wide-.030), (R+.074+tall, wide-.17)):
                v.append((ax - c*r*(1.03), side*y, R + s*r))
        f = [(i*5+j, i*5+j+1, (i+1)*5+j+1, (i+1)*5+j) for i in range(N) for j in range(4)]
        o = obj("flare", v, f, gloss if ALPHA else black); k = o.modifiers.new("t", "SOLIDIFY"); k.thickness = .008
        for d in (30, 62, 94, 126, 158):
            t = math.radians(d); bpy.ops.mesh.primitive_uv_sphere_add(radius=.009, segments=10, ring_count=6, location=(ax-math.cos(t)*(R+.078)*1.03, side*(wide-.004), R+math.sin(t)*(R+.078))); bpy.context.object.data.materials.append(rim)

# ---- wheels
def wheel(x, y, side, w):
    def turn(prof, m, seg=72):
        v = [(x + r*math.cos(2*math.pi*i/seg), y + side*d, R + r*math.sin(2*math.pi*i/seg)) for i in range(seg) for r, d in prof]; n = len(prof)
        obj("turn", v, [(i*n+j, i*n+j+1, ((i+1)%seg)*n+j+1, ((i+1)%seg)*n+j) for i in range(seg) for j in range(n-1)], m)
    turn([(.245,-w), (.315,-w), (R,-w+.03), (R,-.03), (.318,0), (.262,.006), (.245,-.012)], rubber)
    turn([(.252,-.004), (.246,.004), (.236,-.004), (.226,-.075), (.205,-.10), (.20,-w)], rim)
    turn([(.0,-.125), (.165,-.125), (.165,-.14)], disc)
    turn([(.0,-.028), (.034,-.028), (.042,-.045), (.05,-.10)], rim)
    for i in range(6):
        t = 2*math.pi*i/6 + .3
        for off in (-.115, .115):
            v = []
            for r, d, h in ((.035,-.045,.012), (.232,-.062,.010)):
                for a, dd in ((-1,0), (1,0), (1,-.03), (-1,-.03)):
                    ang = t + off*(r/.232)*1.0
                    px, pz = r*math.cos(ang) - a*h*math.sin(ang), r*math.sin(ang) + a*h*math.cos(ang)
                    v.append((x+px, y+side*(d+dd), R+pz))
            obj("spoke", v, [(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7),(0,3,2,1),(4,5,6,7)], rim, False, 0, .003)
    v = []
    for a in (150, 165, 180, 195, 210):
        for r in (.10, .175):
            for d in (-.085, -.15): v.append((x+r*math.cos(math.radians(a)), y+side*d, R+r*math.sin(math.radians(a))))
    obj("caliper", v, [q for i in range(4) for q in ((i*4,i*4+2,i*4+6,i*4+4),(i*4+2,i*4+3,i*4+7,i*4+6),(i*4+1,i*4+5,i*4+7,i*4+3))], caliper, False)
for side in (-1, 1): wheel(AX[0], side*.955, side, .25); wheel(AX[1], side*1.0, side, .30)

# ---- cabin: dark glass with a painted roof and pillars over it
def cab(x, wb, wt, zb, zt): return [(x, 0, zb), (x, wb, zb), (x, wb*.995, zb+(zt-zb)*.30), (x, wt, zb+(zt-zb)*.90), (x, wt*.90, zt), (x, 0, zt+.012)]
CB = [(1.42,.70,.69,.76,.79),(1.72,.745,.66,.76,.965),(2.10,.765,.605,.77,1.165),(2.45,.77,.60,.78,1.195),(2.80,.765,.60,.79,1.18),(3.20,.745,.61,.81,1.09),(3.66,.70,.62,.83,.935),(3.95,.64,.60,.84,.88)]
loft("cabin", [cab(*c) for c in CB], glass, 3, {1: .5, 3: .55})
def skin(name, idx, lo, hi, off=.010):
    rows = []
    for c in idx:
        x, wb, wt, zb, zt = c; rows.append([(x, 0, zt+.012+off), (x, wt*.55, zt+.010+off), (x, wt*.90+off*.3, zt+off*.8), (x, wt+off, zb+(zt-zb)*.90+off*.3)])
    o = loft(name, rows, paint, 3, {2: .3}, False); k = o.modifiers.new("t", "SOLIDIFY"); k.thickness = .012; k.offset = 0
    return o
roofrow = [(2.02,.76,.622,.77,1.128),(2.10,.765,.605,.77,1.165),(2.45,.77,.60,.78,1.195),(2.80,.765,.60,.79,1.18),(2.98,.757,.603,.80,1.146)]
skin("roof", roofrow, 0, 0)
def tube(pts, r, m, flat=1):
    c = bpy.data.curves.new("t", "CURVE"); c.dimensions = "3D"; c.bevel_depth = r; c.bevel_resolution = 3; s = c.splines.new("NURBS"); s.points.add(len(pts)-1); s.use_endpoint_u = True; s.order_u = 3
    for p, q in zip(s.points, pts): p.co = (*q, 1)
    o = bpy.data.objects.new("t", c); c.materials.append(m); sc.collection.objects.link(o); return o
for y in (-1, 1):
    tube([(1.44, y*.70, .785), (1.74, y*.672, .945), (2.04, y*.628, 1.125)], .021, paint)            # front pillar
    tube([(2.04, y*.628, 1.125), (2.45, y*.612, 1.165), (2.9, y*.612, 1.135), (3.3, y*.628, 1.03), (3.72, y*.65, .90)], .019, paint)  # over the door
    tube([(2.60, y*.772, .82), (2.68, y*.70, .99), (2.70, y*.615, 1.15)], .024, gloss)                 # door pillar
    tube([(3.18, y*.762, .84), (3.40, y*.70, .97), (3.46, y*.64, 1.0)], .040, paint)
    tube([(1.42, y*.765, .782), (2.3, y*.79, .806), (3.3, y*.775, .852)], .010, black)                   # window line
    # mirror
    box("mir", (1.70, y*.80 - .0, .845), (1.80, y*.97, .925), paint, .022); tube([(1.76, y*.76, .80), (1.76, y*.85, .87)], .012, black)
    # skirt with a small fin, door line, handle
    box("skirt", (1.36, y*.86, .105), (3.02, y*1.0, .155), gloss, .012)
    tube([(1.62, y*.893, .25), (1.60, y*.90, .55), (1.66, y*.86, .765)], .0035, black); tube([(2.72, y*.905, .25), (2.76, y*.908, .55), (2.70, y*.875, .80)], .0035, black)
    box("handle", (2.46, y*.885, .655), (2.62, y*.905, .68), black, .006)
    # nose: slim lamps, side markers, corner ducts
    box("lampcase", (-.016, y*.25, .425), (.16, y*.74, .500), gloss, .014)
    for a, b in ((.29, .48), (.52, .71)): box("lamp", (-.026, y*a, .447), (.05, y*b, .486), head, .010)
    box("mark", (.36, y*.875, .47), (.46, y*.915, .495), marker, .005)
    box("duct", (-.004, y*.60, .20), (.10, y*.775, .37), hole, .02); box("canard", (.10, y*.80, .30), (.42, y*.985, .312), gloss, .004); box("canard2", (.16, y*.83, .40), (.42, y*.965, .41), gloss, .004)
# nose opening, splitter, tow strap, bonnet vents
box("mouth", (-.006, -.52, .185), (.12, .52, .365), hole, .02); 
for z in (.225, .272, .319): box("slat", (-.014, -.50, z), (.02, .50, z + .008), black, .002)
box("splitter", (-.13, -.86, .100), (.55, .86, .122), gloss, .008)
for y in (-.55, .55): tube([(-.10, y, .12), (.02, y*.98, .24)], .006, rim)
box("tow", (-.12, .36, .215), (.0, .40, .245), caliper, .006)
for i in range(4): 
    for y in (-1, 1): box("vent", (.80+.085*i, y*.20, .725+.013*i), (.845+.085*i, y*.46, .757+.011*i), black, .006)
# ducktail and a low lip on stands
box("duck", (4.22, -.80, .905), (4.50, .80, .935), gloss, .012)
if ALPHA:
    for y in (-.45, .45): box("stand", (4.12, y-.012, .90), (4.30, y+.012, 1.085), gloss, .004)
    box("wing", (4.06, -.84, 1.08), (4.40, .84, 1.102), gloss, .010)

# ---- the garage
floor = mat("floor", (.010, .014, .012), .16); 
nt = floor.node_tree; b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED"); no = nt.nodes.new("ShaderNodeTexNoise"); no.inputs["Scale"].default_value = 1.7; no.inputs["Detail"].default_value = 8
ra = nt.nodes.new("ShaderNodeValToRGB"); ra.color_ramp.elements[0].position = .42; ra.color_ramp.elements[0].color = (.05,.05,.05,1); ra.color_ramp.elements[1].position = .62; ra.color_ramp.elements[1].color = (.42,.42,.42,1)
nt.links.new(no.outputs["Fac"], ra.inputs[0]); nt.links.new(ra.outputs[0], b.inputs["Roughness"])
wall = mat("wall", (.045, .085, .062), .55); pillar = mat("pillar", (.09, .11, .10), .6); stripe = mat("stripe", (.55, .02, .015), .5)
box("floor", (-30, -30, -.1), (30, 30, 0), floor, 0)
box("wall", (6.6, -30, 0), (6.9, 30, 6), wall, 0); box("wallband", (6.55, -30, .55), (6.6, 30, .72), stripe, 0)
for y in (-7.5, -2.8, 1.9, 6.6): box("pil", (5.6, y-.22, 0), (6.04, y+.22, 6), pillar, .02)
def light(loc, rot, size, power, color):
    l = bpy.data.lights.new("l", "AREA"); l.shape = "RECTANGLE"; l.size, l.size_y = size; l.energy = power; l.color = color
    o = bpy.data.objects.new("l", l); o.visible_glossy = size[0] > 1; o.location = loc; o.rotation_euler = [math.radians(a) for a in rot]; sc.collection.objects.link(o); return o
tubem = mat("tube", (.80, 1, .86), .3, emit=30)
for x, y in ((2.3, -.4), (2.3, 3.6)):
    bpy.ops.mesh.primitive_cylinder_add(radius=.035, depth=2.6, location=(x, y, 4.6), rotation=(0, math.pi/2, 0)); bpy.context.object.data.materials.append(tubem)
    light((x, y, 4.5), (0, 0, 0), (2.6, .3), 85, (.78, 1, .86))
light((-3.4, -4.4, 1.9), (68, 0, -38), (3.6, .5), 190, (.72, 1, .84))                 # a long soft edge down the near side
light((4.6, -4.6, 1.1), (86, 0, 35), (.8, 1.2), 90 if LIT else 40, (1, .05, .03)).visible_camera = False      # red from behind
light((1.0, 5.2, 1.0), (90, 0, 180), (3, .5), 60, (1, .10, .05))
if LIT:
    for y in (-.58, .58):
        l = bpy.data.lights.new("h", "SPOT"); l.energy = 240; l.spot_size = math.radians(62); l.spot_blend = .8; l.color = (1, .92, .76); l.shadow_soft_size = .06
        o = bpy.data.objects.new("h", l); o.location = (-.16, y, .44); o.rotation_euler = (0, math.radians(82), 0); sc.collection.objects.link(o)
    light((2.2, 0, .085), (0, 0, 0), (2.4, 1.3), 26, (1, .03, .02))                        # under the car
w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.010, .020, .015, 1); w.node_tree.nodes["Background"].inputs[1].default_value = 1

cam = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", cam); sc.collection.objects.link(co); sc.camera = co
def look(eye, at, lens, sx=0, sy=0):
    co.location = eye; co.rotation_euler = (Vector(at) - Vector(eye)).to_track_quat("-Z", "Y").to_euler(); cam.lens = lens; cam.shift_x = sx; cam.shift_y = sy
if VIEW == "icon": look((-4.6, -2.15, .42), (.75, -.06, .58), 47); sc.render.resolution_x = sc.render.resolution_y = W
else: look((-4.7, -3.5, .78), (1.7, .0, .70), 34.5, .243, .026); sc.render.resolution_x = W; sc.render.resolution_y = W*9//16
sc.render.engine = "CYCLES"; sc.cycles.samples = S; sc.cycles.use_denoising = True; sc.cycles.max_bounces = 7; sc.cycles.sample_clamp_indirect = 4
sc.view_settings.view_transform = "AgX"; sc.view_settings.look = "AgX - High Contrast"; sc.view_settings.exposure = .7
sc.render.filepath = OUT; sc.render.image_settings.file_format = "PNG"
bpy.ops.render.render(write_still=True)
