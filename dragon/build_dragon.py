#!/usr/bin/env python3
"""Build a stylized 'cool looking dragon' game-asset model from ~60 simple parts.

Outputs (written next to this script):
  dragon_model.obj + dragon_model.mtl  - exact geometry, one named object per part, MTL colors
  build_dragon.lua                     - Roblox Studio Command Bar script that rebuilds the
                                         dragon natively from Parts with the same colors/names
  dragon_preview.png                   - 4-view render of the actual mesh (verification)

All geometry is convex-per-part; faces are triangulated on export.
Units: 1 unit = 1 stud. Ground plane y = 0. Dragon faces +Z.
"""
import math
import os

OUT = os.path.dirname(os.path.abspath(__file__))

# ------------------------------------------------------------------ math ---
def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0])

def vadd(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])

def vsub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])

def vmul(a, s):
    return (a[0] * s, a[1] * s, a[2] * s)

def vlen(a):
    return math.sqrt(dot(a, a))

def vnorm(a):
    l = vlen(a)
    return (a[0] / l, a[1] / l, a[2] / l)

def deg(d):
    return d * math.pi / 180.0

def rot_x(d):
    c, s = math.cos(deg(d)), math.sin(deg(d))
    return ((1, 0, 0), (0, c, -s), (0, s, c))

def rot_y(d):
    c, s = math.cos(deg(d)), math.sin(deg(d))
    return ((c, 0, s), (0, 1, 0), (-s, 0, c))

def rot_z(d):
    c, s = math.cos(deg(d)), math.sin(deg(d))
    return ((c, -s, 0), (s, c, 0), (0, 0, 1))

def matmul(a, b):
    return tuple(
        tuple(sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3))
        for i in range(3)
    )

def euler_mat(rx, ry, rz):
    """R = Rz @ Ry @ Rx (X applied first)."""
    return matmul(rot_z(rz), matmul(rot_y(ry), rot_x(rx)))

def ident():
    return ((1.0, 0.0, 0.0), (0.0, 1.0, 0.0), (0.0, 0.0, 1.0))

def mirror_mat(m):
    """S @ M @ S with S = diag(-1,1,1): mirror across the YZ plane."""
    return tuple(
        tuple(((-1 if i == 0 else 1) * m[i][j] * (-1 if j == 0 else 1))
              for j in range(3))
        for i in range(3)
    )

def xform(m, v, p):
    return (
        m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2] + p[0],
        m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2] + p[1],
        m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2] + p[2],
    )

def xform_dir(m, v):
    return (
        m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2],
        m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
        m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2],
    )

# ------------------------------------------------------------- materials ---
COLORS = {
    "green":    (0.235, 0.443, 0.220),   # forest green body
    "dgreen":   (0.157, 0.310, 0.145),   # darker green scale patches
    "cream":    (0.925, 0.878, 0.769),   # belly, cheeks, wing membranes
    "charcoal": (0.157, 0.165, 0.176),   # horns, claws, feet, spikes, nose, mouth
    "amber":    (0.878, 0.573, 0.153),   # eyes
    "white":    (0.950, 0.950, 0.950),   # eye highlights
}

PARTS = []  # dicts: name, color, verts[(xyz)], triangles[(i,j,k)], lua(dict)

def _register(name, color, verts, faces, lua):
    """faces: list of tuples (>=3). Fixes winding outward, triangulates."""
    # part center (average) for outward test
    cx = sum(v[0] for v in verts) / len(verts)
    cy = sum(v[1] for v in verts) / len(verts)
    cz = sum(v[2] for v in verts) / len(verts)
    center = (cx, cy, cz)
    tris = []
    for f in faces:
        # Newell normal
        nx = ny = nz = 0.0
        for i in range(len(f)):
            x1, y1, z1 = verts[f[i]]
            x2, y2, z2 = verts[f[(i + 1) % len(f)]]
            nx += (y1 - y2) * (z1 + z2)
            ny += (z1 - z2) * (x1 + x2)
            nz += (x1 - x2) * (y1 + y2)
        fc = (sum(verts[i][0] for i in f) / len(f),
              sum(verts[i][1] for i in f) / len(f),
              sum(verts[i][2] for i in f) / len(f))
        flip = dot((nx, ny, nz), vsub(fc, center)) < 0
        ff = list(f) if not flip else list(reversed(f))
        for k in range(1, len(ff) - 1):  # fan triangulation (convex faces)
            tris.append((ff[0], ff[k], ff[k + 1]))
    PARTS.append({"name": name, "color": color, "verts": list(verts),
                  "tris": tris, "lua": lua})

# --------------------------------------------------------- part builders ---
def _box_verts(size, bevel):
    hx, hy, hz = size[0] / 2, size[1] / 2, size[2] / 2
    if bevel <= 0:
        vs = []
        for sx in (-1, 1):
            for sy in (-1, 1):
                for sz in (-1, 1):
                    vs.append((sx * hx, sy * hy, sz * hz))
        # index: (sx,sy,sz) -> i = (sx>0)*4 + (sy>0)*2 + (sz>0)
        def i(sx, sy, sz):
            return (1 if sx > 0 else 0) * 4 + (1 if sy > 0 else 0) * 2 + (1 if sz > 0 else 0)
        faces = [
            (i(-1, -1, -1), i(-1, -1, 1), i(-1, 1, 1), i(-1, 1, -1)),   # -x
            (i(1, -1, -1), i(1, 1, -1), i(1, 1, 1), i(1, -1, 1)),       # +x
            (i(-1, -1, -1), i(1, -1, -1), i(1, -1, 1), i(-1, -1, 1)),   # -y
            (i(-1, 1, -1), i(-1, 1, 1), i(1, 1, 1), i(1, 1, -1)),       # +y
            (i(-1, -1, -1), i(-1, 1, -1), i(1, 1, -1), i(1, -1, -1)),   # -z
            (i(-1, -1, 1), i(1, -1, 1), i(1, 1, 1), i(-1, 1, 1)),       # +z
        ]
        return vs, faces

    b = min(bevel, hx * 0.9, hy * 0.9, hz * 0.9)
    vs, idx = [], {}
    def add(key, p):
        idx[key] = len(vs)
        vs.append(p)
    # 24 vertices: 3 groups of 8, keyed by which axis is held at full extent
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                add(("x", sx, sy, sz), (sx * hx, sy * (hy - b), sz * (hz - b)))
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                add(("y", sx, sy, sz), (sx * (hx - b), sy * hy, sz * (hz - b)))
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                add(("z", sx, sy, sz), (sx * (hx - b), sy * (hy - b), sz * hz))
    def ix(sx, sy, sz):  # X-group vertex (x = +-hx)
        return idx[("x", sx, sy, sz)]
    def iy(sx, sy, sz):  # Y-group vertex (y = +-hy)
        return idx[("y", sx, sy, sz)]
    def iz(sx, sy, sz):  # Z-group vertex (z = +-hz)
        return idx[("z", sx, sy, sz)]
    faces = []
    # 6 flat faces
    for sx in (-1, 1):
        faces.append((ix(sx, -1, -1), ix(sx, -1, 1), ix(sx, 1, 1), ix(sx, 1, -1)))
    for sy in (-1, 1):
        faces.append((iy(-1, sy, -1), iy(1, sy, -1), iy(1, sy, 1), iy(-1, sy, 1)))
    for sz in (-1, 1):
        faces.append((iz(-1, -1, sz), iz(-1, 1, sz), iz(1, 1, sz), iz(1, -1, sz)))
    # 12 edge chamfers
    for sx in (-1, 1):
        for sy in (-1, 1):  # edge along z between x and y faces
            faces.append((ix(sx, sy, -1), ix(sx, sy, 1), iy(sx, sy, 1), iy(sx, sy, -1)))
    for sx in (-1, 1):
        for sz in (-1, 1):  # edge along y between x and z faces
            faces.append((ix(sx, -1, sz), ix(sx, 1, sz), iz(sx, 1, sz), iz(sx, -1, sz)))
    for sy in (-1, 1):
        for sz in (-1, 1):  # edge along x between y and z faces
            faces.append((iy(-1, sy, sz), iy(1, sy, sz), iz(1, sy, sz), iz(-1, sy, sz)))
    # 8 corner triangles
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                faces.append((ix(sx, sy, sz), iy(sx, sy, sz), iz(sx, sy, sz)))
    return vs, faces

def add_box(name, color, center, size, euler=(0, 0, 0), bevel=0.0, mirror=False):
    R = euler_mat(*euler)
    if mirror:
        R = mirror_mat(R)
        center = (-center[0], center[1], center[2])
    lv, lf = _box_verts(size, bevel)
    verts = [xform(R, v, center) for v in lv]
    _register(name, color, verts, lf, {
        "shape": "Block", "size": size, "pos": center, "R": R,
    })

def _cyl_frame(d):
    ref = (1.0, 0.0, 0.0) if abs(d[0]) < 0.9 else (0.0, 1.0, 0.0)
    u = vnorm(cross(d, ref))
    v = cross(d, u)
    return u, v

def add_cyl(name, color, base, direction, length, r1, r2, segs=12, mirror=False):
    d = vnorm(direction)
    if mirror:
        base = (-base[0], base[1], base[2])
        d = (-d[0], d[1], d[2])
    u, v = _cyl_frame(d)
    top = vadd(base, vmul(d, length))
    verts, faces = [], []
    for i in range(segs):  # bottom ring
        a = 2 * math.pi * i / segs
        c, s = math.cos(a), math.sin(a)
        verts.append(vadd(base, vadd(vmul(u, c * r1), vmul(v, s * r1))))
    for i in range(segs):  # top ring
        a = 2 * math.pi * i / segs
        c, s = math.cos(a), math.sin(a)
        verts.append(vadd(top, vadd(vmul(u, c * r2), vmul(v, s * r2))))
    verts.append(base)          # 2*segs   bottom center
    verts.append(top)           # 2*segs+1 top center
    for i in range(segs):
        j = (i + 1) % segs
        faces.append((i, j, segs + j, segs + i))          # side
        faces.append((2 * segs, j, i))                    # bottom cap
        faces.append((2 * segs + 1, segs + i, segs + j))  # top cap
    # rotation matrix for Roblox CFrame: local X along d, Y=u, Z=v (u x v = d)
    R = ((d[0], u[0], v[0]),
         (d[1], u[1], v[1]),
         (d[2], u[2], v[2]))
    # note: columns must be (X=d, Y=u, Z=v) -> rows as written above are
    # r_ij = axis_j[i]; build explicitly:
    R = ((d[0], u[0], v[0]),
         (d[1], u[1], v[1]),
         (d[2], u[2], v[2]))
    _register(name, color, verts, faces, {
        "shape": "Cylinder", "size": (length, 2 * r1, 2 * r1),
        "pos": base, "R": R,
    })

def _poly_area(pts):
    a = 0.0
    for i in range(len(pts)):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % len(pts)]
        a += x1 * y2 - x2 * y1
    return a / 2.0

def add_poly(name, color, origin, u, v, pts2d, thickness, lua=None, mirror=False):
    """Extruded flat panel. pts2d in (u,v) local 2D coords; thickness along w = u x v."""
    if mirror:
        origin = (-origin[0], origin[1], origin[2])
        u = (-u[0], u[1], u[2])
        v = (-v[0], v[1], v[2])
    pts = list(pts2d)
    if _poly_area(pts) < 0:
        pts.reverse()  # ensure CCW in (u,v)
    w = vnorm(cross(u, v))
    t = thickness / 2.0
    n = len(pts)
    verts = []
    for (a, b) in pts:  # front cap (+w)
        verts.append(vadd(origin, vadd(vmul(u, a), vadd(vmul(v, b), vmul(w, t)))))
    for (a, b) in pts:  # back cap (-w)
        verts.append(vadd(origin, vadd(vmul(u, a), vadd(vmul(v, b), vmul(w, -t)))))
    verts.append(vadd(origin, vmul(w, t)))    # 2n   front center
    verts.append(vadd(origin, vmul(w, -t)))   # 2n+1 back center
    faces = []
    # triangulate caps with ear clipping (polygons may be concave)
    tris2d = earclip(pts)
    for (i0, i1, i2) in tris2d:
        faces.append((i0, i1, i2))
        faces.append((n + i2, n + i1, n + i0))
    for i in range(n):
        j = (i + 1) % n
        faces.append((i, n + i, n + j, j))  # side
    if lua is not None:
        lua = dict(lua)
    else:
        # default Lua: bounding rectangle in the (u,v) plane
        us = [p[0] for p in pts]
        vs_ = [p[1] for p in pts]
        cu, cv = (min(us) + max(us)) / 2, (min(vs_) + max(vs_)) / 2
        lua = {"shape": "Block",
               "size": (thickness, max(us) - min(us), max(vs_) - min(vs_)),
               "pos": vadd(origin, vadd(vmul(u, cu), vmul(v, cv))),
               "R": ((u[0], w[0], v[0]), (u[1], w[1], v[1]), (u[2], w[2], v[2]))}
    _register(name, color, verts, faces, lua)

def earclip(pts):
    """Ear-clipping triangulation for a simple CCW polygon. Returns index triples."""
    idx = list(range(len(pts)))
    def cross2(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
    def inside(p, a, b, c):
        d1 = cross2(a, b, p)
        d2 = cross2(b, c, p)
        d3 = cross2(c, a, p)
        return (d1 >= -1e-9) and (d2 >= -1e-9) and (d3 >= -1e-9)
    tris = []
    guard = 0
    while len(idx) > 3 and guard < 1000:
        guard += 1
        ear_found = False
        for k in range(len(idx)):
            i0 = idx[k - 1]
            i1 = idx[k]
            i2 = idx[(k + 1) % len(idx)]
            a, b, c = pts[i0], pts[i1], pts[i2]
            if cross2(a, b, c) <= 1e-9:  # reflex or degenerate
                continue
            bad = False
            for m in idx:
                if m in (i0, i1, i2):
                    continue
                if inside(pts[m], a, b, c):
                    bad = True
                    break
            if bad:
                continue
            tris.append((i0, i1, i2))
            idx.pop(k)
            ear_found = True
            break
        if not ear_found:
            break  # give up: fan fallback
    if len(idx) == 3:
        tris.append((idx[0], idx[1], idx[2]))
    elif len(idx) > 3:
        for k in range(1, len(idx) - 1):
            tris.append((idx[0], idx[k], idx[k + 1]))
    return tris

# =====================================================================
#  DRAGON GEOMETRY  (60 parts, ground y=0, faces +Z)
# =====================================================================
def build_dragon():
    # ---- torso / belly / neck / head ----
    add_box("Torso", "green", (0, 2.0, 0), (2.2, 1.8, 3.6), bevel=0.12)
    add_box("BellyPlate", "cream", (0, 1.05, 0), (1.6, 0.3, 3.2))
    add_box("Neck", "green", (0, 2.7, 2.1), (1.3, 1.5, 1.3), euler=(15, 0, 0), bevel=0.1)
    add_box("NeckBelly", "cream", (0, 1.87, 2.19), (0.9, 0.25, 1.1), euler=(15, 0, 0))
    add_box("Head", "green", (0, 3.3, 2.9), (1.5, 1.1, 1.4), bevel=0.1)
    add_box("Snout", "green", (0, 3.12, 3.85), (0.9, 0.6, 0.9), bevel=0.07)
    add_box("Nose", "charcoal", (0, 3.25, 4.33), (0.3, 0.16, 0.08))
    add_box("Mouth", "charcoal", (0, 2.97, 4.33), (0.5, 0.07, 0.08))
    # eyes / highlights / cheeks on the flat FRONT face of the head (z = 3.6)
    # NOTE: left-side inputs are already signed/mirrored; never pass mirror=True here.
    for side, sx in (("L", -1), ("R", 1)):
        add_box(f"Eye_{side}", "amber", (sx * 0.5, 3.58, 3.615),
                (0.26, 0.26, 0.06), bevel=0.02)
        add_box(f"EyeHighlight_{side}", "white", (sx * 0.46, 3.63, 3.665),
                (0.08, 0.08, 0.04))
        add_box(f"Cheek_{side}", "cream", (sx * 0.56, 3.1, 3.61),
                (0.16, 0.16, 0.05))

    # ---- horns: 3 straight tapering segments each, visible angles ----
    for side, sx in (("L", -1), ("R", 1)):
        base = (sx * 0.45, 3.8, 2.55)
        d1 = vnorm((0, 0.707, -0.707))
        p1 = vadd(base, vmul(d1, 0.55))
        d2 = vnorm((0, 0.342, -0.940))
        p2 = vadd(p1, vmul(d2, 0.45))
        d3 = vnorm((0, 0.105, -0.995))
        add_cyl(f"Horn_{side}_1", "charcoal", base, d1, 0.55, 0.13, 0.10)
        add_cyl(f"Horn_{side}_2", "charcoal", p1, d2, 0.45, 0.10, 0.075)
        add_cyl(f"Horn_{side}_3", "charcoal", p2, d3, 0.35, 0.075, 0.02)

    # ---- back spikes: 5 identical cones, two sizes ----
    spike_dir = vnorm((0, 1, -0.25))
    add_cyl("Spike_Neck", "charcoal", (0, 3.31, 1.9), spike_dir, 0.30, 0.12, 0.012)
    add_cyl("Spike_Torso_1", "charcoal", (0, 2.9, 1.1), spike_dir, 0.45, 0.14, 0.015)
    add_cyl("Spike_Torso_2", "charcoal", (0, 2.9, 0.0), spike_dir, 0.45, 0.14, 0.015)
    add_cyl("Spike_Torso_3", "charcoal", (0, 2.9, -1.1), spike_dir, 0.45, 0.14, 0.015)
    add_cyl("Spike_Tail", "charcoal", (0, 2.4, -2.45), spike_dir, 0.30, 0.10, 0.012)

    # ---- tail: 4 straight tapering segments at visible angles + spade fin ----
    add_box("Tail_1", "green", (0, 2.05, -2.25), (0.85, 0.7, 1.1))
    add_box("Tail_2", "green", (0, 2.11, -3.25), (0.70, 0.6, 0.9), euler=(8, 0, 0))
    add_box("Tail_3", "green", (0, 2.27, -4.04), (0.55, 0.48, 0.7), euler=(16, 0, 0))
    add_box("Tail_4", "green", (0, 2.47, -4.61), (0.40, 0.36, 0.5), euler=(24, 0, 0))
    # spade fin: flat notched panel aligned with the last tail segment
    fu = xform_dir(rot_x(24), (0, 1, 0))   # up in tail frame
    fv = xform_dir(rot_x(24), (0, 0, -1))  # back in tail frame
    fin_pts = [(0, 0), (0.26, 0.10), (0.14, 0.28), (0.30, 0.50),
               (0, 0.62), (-0.30, 0.50), (-0.14, 0.28), (-0.26, 0.10)]
    # Lua approx: diamond block covering the spade
    fin_c = vadd((0, 2.57, -4.83), vmul(fv, 0.31))
    fin_R = rot_x(24 + 45)
    add_poly("TailFin", "charcoal", (0, 2.57, -4.83), fu, fv, fin_pts, 0.09,
             lua={"shape": "Block", "size": (0.09, 0.495, 0.495),
                  "pos": fin_c, "R": fin_R})

    # ---- legs: 4 legs apart, upper+lower+foot+2 claws ----
    for side, sx in (("L", -1), ("R", 1)):
        for end, z in (("F", 1.15), ("R", -1.15)):
            add_box(f"UpperLeg_{side}{end}", "green",
                    (sx * 1.02, 1.425, z), (0.5, 0.85, 0.55),
                    euler=(0, 0, -8 if sx > 0 else 8))
            add_box(f"LowerLeg_{side}{end}", "green",
                    (sx * 1.14, 0.715, z), (0.4, 0.65, 0.45),
                    euler=(0, 0, -6 if sx > 0 else 6))
            foot_z = 1.28 if end == "F" else -1.05
            add_box(f"Foot_{side}{end}", "charcoal",
                    (sx * 1.16, 0.20, foot_z), (0.52, 0.40, 0.68),
                    bevel=0.05)
            claw_dir = vnorm((0, -0.15, 1))
            for ci, dx in enumerate((0.14, -0.14), start=1):
                add_cyl(f"Claw_{side}{end}_{ci}", "charcoal",
                        (sx * (1.16 + dx), 0.10, foot_z + 0.32),
                        claw_dir, 0.30, 0.075, 0.01)

    # ---- wings: 3 rod bones along the top edge + 1 notched membrane panel ----
    # The wing plane is steep (arm out, membrane sweeping down-and-back) so the
    # wing reads clearly from the front, side and hero views.
    for side, sx in (("L", -1), ("R", 1)):
        S = (sx * 0.95, 2.7, 0.55)                       # shoulder, on the torso
        ex = vnorm((sx * 0.90, 0.28, -0.34))             # along the arm: out, up, swept back
        em_raw = (sx * 0.15, -0.80, -0.62)               # membrane: down and back
        dproj = dot(em_raw, ex)
        em = vnorm((em_raw[0] - ex[0] * dproj,
                    em_raw[1] - ex[1] * dproj,
                    em_raw[2] - ex[2] * dproj))           # perpendicular to ex
        # polygon in (a along ex, b along em) local coords; top edge = bone line
        mem_pts = [(0, 0), (1.7, -0.15), (3.4, -0.25), (4.5, -0.35),
                   (4.2, 0.90), (3.70, 0.60), (3.30, 1.50), (2.85, 1.15),
                   (1.60, 1.60), (0.30, 0.90)]
        def wpt(a, b):
            return vadd(S, vadd(vmul(ex, a), vmul(em, b)))
        E, W, T = wpt(1.7, -0.15), wpt(3.4, -0.25), wpt(4.5, -0.35)
        b1d, b1l = vsub(E, S), vlen(vsub(E, S))
        b2d, b2l = vsub(W, E), vlen(vsub(W, E))
        b3d, b3l = vsub(T, W), vlen(vsub(T, W))
        add_cyl(f"WingBone_{side}_1", "charcoal", S, b1d, b1l, 0.13, 0.10)
        add_cyl(f"WingBone_{side}_2", "charcoal", E, b2d, b2l, 0.10, 0.075)
        add_cyl(f"WingBone_{side}_3", "charcoal", W, b3d, b3l, 0.075, 0.02)
        # Lua approx: one slab covering the membrane bbox in the wing plane
        rpos = wpt(2.25, 0.625)                          # bbox center: a 0..4.5, b -0.35..1.6
        wdir = vnorm(cross(ex, em))
        Rm = ((ex[0], em[0], wdir[0]),
              (ex[1], em[1], wdir[1]),
              (ex[2], em[2], wdir[2]))                    # columns (ex, em, w) right-handed
        add_poly(f"WingMembrane_{side}", "cream", S, ex, em, mem_pts, 0.07,
                 lua={"shape": "Block", "size": (4.5, 1.95, 0.07),
                      "pos": rpos, "R": Rm})

    # ---- scale markings: 2 chunky flat patches on the torso top face ----
    for side, sx in (("L", -1), ("R", 1)):
        add_box(f"ScalePatch_{side}", "dgreen",
                (sx * 0.5, 2.91, -0.3), (0.6, 0.05, 0.8))

build_dragon()

# ------------------------------------------------------------- validate ---
def validate():
    names = [p["name"] for p in PARTS]
    assert len(names) == len(set(names)), "duplicate part names"
    assert 40 <= len(PARTS) <= 60, f"part count {len(PARTS)} outside 40-60"
    ymin = min(v[1] for p in PARTS for v in p["verts"])
    ymax = max(v[1] for p in PARTS for v in p["verts"])
    xmin = min(v[0] for p in PARTS for v in p["verts"])
    xmax = max(v[0] for p in PARTS for v in p["verts"])
    zmin = min(v[2] for p in PARTS for v in p["verts"])
    zmax = max(v[2] for p in PARTS for v in p["verts"])
    tris = sum(len(p["tris"]) for p in PARTS)
    print(f"parts={len(PARTS)} triangles={tris}")
    print(f"bounds x=[{xmin:.2f},{xmax:.2f}] y=[{ymin:.2f},{ymax:.2f}] z=[{zmin:.2f},{zmax:.2f}]")
    assert ymin >= -0.001, f"model dips below ground: {ymin}"
    return tris

# ---------------------------------------------------------- OBJ / MTL ------
def write_obj():
    obj_path = os.path.join(OUT, "dragon_model.obj")
    mtl_path = os.path.join(OUT, "dragon_model.mtl")
    with open(mtl_path, "w") as f:
        f.write("# dragon_model materials\n")
        for key, (r, g, b) in COLORS.items():
            f.write(f"newmtl {key}\n")
            f.write(f"Kd {r:.4f} {g:.4f} {b:.4f}\n")
            f.write("Ka 0.1000 0.1000 0.1000\nKs 0.0200 0.0200 0.0200\nNs 8\n")
            f.write("illum 1\n\n")
    with open(obj_path, "w") as f:
        f.write("# cool looking dragon - 60-part stylized game asset\n")
        f.write("# units: studs, ground y=0, faces +Z\n")
        f.write("mtllib dragon_model.mtl\n")
        voff = 1
        for p in PARTS:
            f.write(f"o {p['name']}\nusemtl {p['color']}\ns off\n")
            for v in p["verts"]:
                f.write(f"v {v[0]:.5f} {v[1]:.5f} {v[2]:.5f}\n")
            for (a, b, c) in p["tris"]:
                f.write(f"f {a + voff} {b + voff} {c + voff}\n")
            voff += len(p["verts"])
    print(f"wrote {os.path.basename(obj_path)}, {os.path.basename(mtl_path)}")

# --------------------------------------------------------------- LUA -------
def write_lua():
    path = os.path.join(OUT, "build_dragon.lua")
    def n(x):
        return f"{x:.4f}".rstrip("0").rstrip(".") if abs(x) > 1e-9 else "0"
    lines = []
    lines.append("-- build_dragon.lua  |  paste this whole script into Studio's Command Bar")
    lines.append("-- (View tab > Command Bar), press Enter once. Builds 'CoolLookingDragon'")
    lines.append("-- in Workspace from 60 native Parts with exact colors and names.")
    lines.append('local model = Instance.new("Model")')
    lines.append('model.Name = "CoolLookingDragon"')
    lines.append("local function addPart(name, shape, sx, sy, sz, cr, cg, cb, x, y, z, m)")
    lines.append("    local p = Instance.new(\"Part\")")
    lines.append("    p.Name = name")
    lines.append('    p.Shape = (shape == "Cylinder") and Enum.PartType.Cylinder or Enum.PartType.Block')
    lines.append("    p.Size = Vector3.new(sx, sy, sz)")
    lines.append("    p.CFrame = CFrame.fromMatrix(Vector3.new(x, y, z),")
    lines.append("        Vector3.new(m[1], m[2], m[3]),")
    lines.append("        Vector3.new(m[4], m[5], m[6]),")
    lines.append("        Vector3.new(m[7], m[8], m[9]))")
    lines.append("    p.Color = Color3.new(cr, cg, cb)")
    lines.append("    p.Material = Enum.Material.SmoothPlastic")
    lines.append("    p.Anchored = true")
    lines.append("    p.CanCollide = false")
    lines.append("    p.TopSurface = Enum.SurfaceType.Smooth")
    lines.append("    p.BottomSurface = Enum.SurfaceType.Smooth")
    lines.append("    p.Parent = model")
    lines.append("end")
    for p in PARTS:
        lua = p["lua"]
        r, g, b = COLORS[p["color"]]
        R = lua["R"]
        m = [R[0][0], R[1][0], R[2][0],   # column X
             R[0][1], R[1][1], R[2][1],   # column Y
             R[0][2], R[1][2], R[2][2]]   # column Z
        sx, sy, sz = lua["size"]
        pos = lua["pos"]
        ms = ", ".join(n(v) for v in m)
        lines.append(
            f'addPart("{p["name"]}", "{lua["shape"]}", {n(sx)}, {n(sy)}, {n(sz)}, '
            f'{n(r)}, {n(g)}, {n(b)}, {n(pos[0])}, {n(pos[1])}, {n(pos[2])}, {{{ms}}})'
        )
    lines.append("model.Parent = workspace")
    lines.append(f'print("Built " .. model.Name .. ": {len(PARTS)} parts")')
    with open(path, "w") as f:
        f.write("\n".join(lines) + "\n")
    print(f"wrote {os.path.basename(path)} ({len(PARTS)} addPart calls)")

# ----------------------------------------------------------- PREVIEW -------
def write_preview():
    import numpy as np
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from mpl_toolkits.mplot3d.art3d import Poly3DCollection

    # collect triangles with colors + per-face flat shading
    tris_all, cols_all = [], []
    light = vnorm((-0.45, 0.75, 0.48))  # from front-upper-left in model space
    for p in PARTS:
        base = COLORS[p["color"]]
        vs = p["verts"]
        for (a, b, c) in p["tris"]:
            v0, v1, v2 = vs[a], vs[b], vs[c]
            n = vnorm(cross(vsub(v1, v0), vsub(v2, v0)))
            shade = 0.72 + 0.28 * max(0.0, dot(n, light))
            tris_all.append([v0, v1, v2])
            cols_all.append(tuple(min(1.0, ch * shade) for ch in base))
    # model space (x, y up, z fwd) -> plot space (x, z, y up)
    def to_plot(v):
        return (v[0], v[2], v[1])
    tris_plot = [[to_plot(v) for v in t] for t in tris_all]

    xs = [v[0] for t in tris_all for v in t]
    ys = [v[2] for t in tris_all for v in t]   # plot y = model z
    zs = [v[1] for t in tris_all for v in t]   # plot z = model y
    margin = 0.4
    xlim = (min(xs) - margin, max(xs) + margin)
    ylim = (min(ys) - margin, max(ys) + margin)
    zlim = (-0.05, max(zs) + margin)
    box = (xlim[1] - xlim[0], ylim[1] - ylim[0], zlim[1] - zlim[0])

    views = [("hero", 50, 15), ("front", 90, 0), ("side", 180, 0), ("back", 270, 0)]
    fig = plt.figure(figsize=(16, 4.6), dpi=150, facecolor="#d9d9d9")
    for i, (label, azim, elev) in enumerate(views):
        ax = fig.add_subplot(1, 4, i + 1, projection="3d", facecolor="#d9d9d9")
        coll = Poly3DCollection(tris_plot, facecolors=cols_all,
                                edgecolors="none", linewidths=0)
        ax.add_collection3d(coll)
        # ground quad for a subtle floor line
        gx = [xlim[0], xlim[1], xlim[1], xlim[0]]
        gy = [ylim[0], ylim[0], ylim[1], ylim[1]]
        ax.plot_surface(np.array([[gx[0], gx[1]], [gx[3], gx[2]]]),
                        np.array([[gy[0], gy[1]], [gy[3], gy[2]]]),
                        np.zeros((2, 2)), color="#cccccc", alpha=1.0, shade=False)
        ax.set_xlim(*xlim); ax.set_ylim(*ylim); ax.set_zlim(*zlim)
        ax.set_box_aspect(box)
        ax.view_init(elev=elev, azim=azim)
        ax.set_axis_off()
        ax.set_title(label, fontsize=11, color="#222222", pad=6)
    fig.suptitle("dragon_model.obj  |  60 parts  |  render of actual mesh",
                 fontsize=11, color="#222222", y=0.025)
    fig.tight_layout(rect=(0, 0.085, 1, 1))
    out = os.path.join(OUT, "dragon_preview.png")
    fig.savefig(out, facecolor=fig.get_facecolor())
    plt.close(fig)
    print(f"wrote {os.path.basename(out)}")

if __name__ == "__main__":
    validate()
    write_obj()
    write_lua()
    write_preview()
    print("done")
