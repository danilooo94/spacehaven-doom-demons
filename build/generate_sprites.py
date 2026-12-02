import os
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(PROJECT_ROOT, "mod", "textures")
MOD_DIR = os.path.join(PROJECT_ROOT, "mod")
os.makedirs(OUT_DIR, exist_ok=True)

# Exact Space Haven isometric compass angles:
# D1 (Down-Left), D2 (Down), D6 (Right), D7 (Up-Left), D8 (Up)
DEMON_DIRS = [
    ("d1", 180.0),
    ("d2", -135.0),
    ("d6", -45.0),
    ("d7", 90.0),
    ("d8", 45.0),
]


# ==============================================================================
# VECTORIZED 3D SIGNED-DISTANCE-FIELD (SDF) ISOMETRIC PIXEL-ART RAYMARCHER
# ==============================================================================
class SDFScene:
    """
    Accumulates smooth-blended organic 3D primitives (capsules, ellipsoids, spheres, tapered horns)
    in local demon coordinates:
      X = forward, Y = right, Z = up
    """
    def __init__(self):
        self.ops = []

    def sphere(self, cx, cy, cz, r, color, k=0.0, emissive=False, bumps=0.0):
        self.ops.append(("sphere", (cx, cy, cz, r, bumps), color, k, emissive))

    def ellipsoid(self, cx, cy, cz, rx, ry, rz, color, k=0.0, emissive=False):
        self.ops.append(("ellipsoid", (cx, cy, cz, rx, ry, rz), color, k, emissive))

    def capsule(self, ax, ay, az, bx, by, bz, r, color, k=0.0, emissive=False, mirror=False):
        self.ops.append(("capsule", (ax, ay, az, bx, by, bz, r), color, k, emissive))
        if mirror:
            self.ops.append(("capsule", (ax, -ay, az, bx, -by, bz, r), color, k, emissive))

    def tapered(self, ax, ay, az, bx, by, bz, ra, rb, color, k=0.0, emissive=False, mirror=False):
        self.ops.append(("tapered", (ax, ay, az, bx, by, bz, ra, rb), color, k, emissive))
        if mirror:
            self.ops.append(("tapered", (ax, -ay, az, bx, -by, bz, ra, rb), color, k, emissive))


def eval_scene(scene, px, py, pz):
    """
    Evaluates (dist, r, g, b, emissive_mask) on numpy arrays px, py, pz.
    """
    d_acc = np.full_like(px, 999.0)
    cr = np.zeros_like(px)
    cg = np.zeros_like(px)
    cb = np.zeros_like(px)
    em = np.zeros_like(px)

    for kind, params, col, k, is_em in scene.ops:
        if kind == "sphere":
            cx, cy, cz, r, bumps = params
            dx = px - cx
            dy = py - cy
            dz = pz - cz
            d = np.sqrt(dx * dx + dy * dy + dz * dz + 1e-8) - r
            if bumps > 0.0:
                d = d + bumps * np.sin(dx * 0.62) * np.sin(dy * 0.62) * np.sin(dz * 0.62)
        elif kind == "ellipsoid":
            cx, cy, cz, rx, ry, rz = params
            qx = (px - cx) / rx
            qy = (py - cy) / ry
            qz = (pz - cz) / rz
            k0 = np.sqrt(qx * qx + qy * qy + qz * qz + 1e-8)
            k1 = np.sqrt(qx * qx / (rx * rx) + qy * qy / (ry * ry) + qz * qz / (rz * rz) + 1e-8)
            d = k0 * (k0 - 1.0) / (k1 + 1e-6)
        elif kind == "capsule":
            ax, ay, az, bx, by, bz, r = params
            pax, pay, paz = px - ax, py - ay, pz - az
            bax, bay, baz = bx - ax, by - ay, bz - az
            b2 = bax * bax + bay * bay + baz * baz + 1e-8
            h = np.clip((pax * bax + pay * bay + paz * baz) / b2, 0.0, 1.0)
            ux, uy, uz = pax - bax * h, pay - bay * h, paz - baz * h
            d = np.sqrt(ux * ux + uy * uy + uz * uz + 1e-8) - r
        else:  # tapered capsule (horns, spikes, claws, fangs, muscular limbs)
            ax, ay, az, bx, by, bz, ra, rb = params
            pax, pay, paz = px - ax, py - ay, pz - az
            bax, bay, baz = bx - ax, by - ay, bz - az
            b2 = bax * bax + bay * bay + baz * baz + 1e-8
            h = np.clip((pax * bax + pay * bay + paz * baz) / b2, 0.0, 1.0)
            ux, uy, uz = pax - bax * h, pay - bay * h, paz - baz * h
            r_interp = ra + (rb - ra) * h
            d = np.sqrt(ux * ux + uy * uy + uz * uz + 1e-8) - r_interp

        r_c, g_c, b_c = col[0] / 255.0, col[1] / 255.0, col[2] / 255.0
        em_val = 1.0 if is_em else 0.0

        if k > 0.001:
            # Smooth polynomial union (organic muscle blending!)
            h_blend = np.clip(0.5 + 0.5 * (d_acc - d) / k, 0.0, 1.0)
            d_new = d_acc * (1.0 - h_blend) + d * h_blend - k * h_blend * (1.0 - h_blend)
            cr = cr * (1.0 - h_blend) + r_c * h_blend
            cg = cg * (1.0 - h_blend) + g_c * h_blend
            cb = cb * (1.0 - h_blend) + b_c * h_blend
            em = em * (1.0 - h_blend) + em_val * h_blend
            d_acc = d_new
        else:
            mask = d < d_acc
            d_acc = np.where(mask, d, d_acc)
            cr = np.where(mask, r_c, cr)
            cg = np.where(mask, g_c, cg)
            cb = np.where(mask, b_c, cb)
            em = np.where(mask, em_val, em)

    return d_acc, cr, cg, cb, em


def render_sdf_isometric(scene, angle_deg, w_out, h_out, scale=1.05, cy_ratio=0.78, outline_rgb=(20, 8, 10)):
    """
    Orthographic 2:1 Space Haven isometric raymarcher with Phong shading, Hellfire rim light,
    emissive bloom halo, and crisp 1px Space Haven dark pixel-art outline.
    """
    W, H = w_out, h_out
    u_grid, v_grid = np.meshgrid(np.arange(W, dtype=np.float32), np.arange(H, dtype=np.float32))

    # Screen coordinates centered at (cx, cy), +sy_up is UP screen
    sx = (u_grid - W * 0.5) / scale
    sy_up = (H * cy_ratio - v_grid) / scale

    # Orthographic camera basis in world (gx, gy, gz):
    # Screen right vector R = (1, -1, 0)/sqrt(2)
    # Isometric camera view direction from (-1, -1, +1.15) looking toward (+1, +1, -1.15)
    rd_w = np.array([0.54, 0.54, -0.645], dtype=np.float32)
    rd_w /= np.linalg.norm(rd_w)
    right_w = np.array([0.70710678, -0.70710678, 0.0], dtype=np.float32)
    up_w = np.cross(right_w, rd_w)
    up_w /= np.linalg.norm(up_w)

    # Rotate ray origin & ray direction into local demon coordinates (-angle_deg around Z)
    rad = math.radians(-angle_deg)
    ca, sa = math.cos(rad), math.sin(rad)

    def to_local(vec):
        return np.array([
            vec[0] * ca - vec[1] * sa,
            vec[0] * sa + vec[1] * ca,
            vec[2]
        ], dtype=np.float32)

    rd = to_local(rd_w)
    r_vec = to_local(right_w)
    u_vec = to_local(up_w)

    # Start rays well in front of the demon bounding box (t = -48..+56)
    ro_x = sx * r_vec[0] + sy_up * u_vec[0] - rd[0] * 46.0
    ro_y = sx * r_vec[1] + sy_up * u_vec[1] - rd[1] * 46.0
    ro_z = sx * r_vec[2] + sy_up * u_vec[2] - rd[2] * 46.0 + 16.0

    t = np.zeros_like(sx)
    hit = np.zeros(sx.shape, dtype=bool)

    for _ in range(34):
        px = ro_x + rd[0] * t
        py = ro_y + rd[1] * t
        pz = ro_z + rd[2] * t
        d, _, _, _, _ = eval_scene(scene, px, py, pz)
        hit |= (d < 0.18)
        step = np.where(hit, 0.0, np.maximum(d * 0.85, 0.15))
        t += step
        if np.all(hit | (t > 98.0)):
            break

    px = ro_x + rd[0] * t
    py = ro_y + rd[1] * t
    pz = ro_z + rd[2] * t
    _, cr, cg, cb, em = eval_scene(scene, px, py, pz)

    # Compute surface normals only on hit pixels for crisp Phong + Rim shading
    eps = 0.22
    nx = np.zeros_like(px)
    ny = np.zeros_like(px)
    nz = np.ones_like(px)
    if np.any(hit):
        hx, hy, hz = px[hit], py[hit], pz[hit]
        d0, _, _, _, _ = eval_scene(scene, hx, hy, hz)
        dxp, _, _, _, _ = eval_scene(scene, hx + eps, hy, hz)
        dyp, _, _, _, _ = eval_scene(scene, hx, hy + eps, hz)
        dzp, _, _, _, _ = eval_scene(scene, hx, hy, hz + eps)
        gx, gy, gz = dxp - d0, dyp - d0, dzp - d0
        inv_l = 1.0 / np.sqrt(gx * gx + gy * gy + gz * gz + 1e-8)
        nx[hit] = gx * inv_l
        ny[hit] = gy * inv_l
        nz[hit] = gz * inv_l

    # Key sunlight + warm Hellfire under-rim light in local space
    sun_l = to_local(np.array([-0.38, -0.15, 0.91], dtype=np.float32))
    sun_l /= np.linalg.norm(sun_l)
    rim_l = to_local(np.array([0.45, -0.65, 0.25], dtype=np.float32))
    rim_l /= np.linalg.norm(rim_l)
    view_l = -rd

    ndotl = np.maximum(0.0, nx * sun_l[0] + ny * sun_l[1] + nz * sun_l[2])
    ndotv = np.maximum(0.0, nx * view_l[0] + ny * view_l[1] + nz * view_l[2])
    rim = np.power(1.0 - ndotv, 2.4) * np.maximum(0.0, nx * rim_l[0] + ny * rim_l[1] + nz * rim_l[2] + 0.35)

    # Halfway specular vector
    hx_v = sun_l[0] + view_l[0]
    hy_v = sun_l[1] + view_l[1]
    hz_v = sun_l[2] + view_l[2]
    hl = math.sqrt(hx_v * hx_v + hy_v * hy_v + hz_v * hz_v) + 1e-6
    hx_v, hy_v, hz_v = hx_v / hl, hy_v / hl, hz_v / hl
    spec = np.power(np.maximum(0.0, nx * hx_v + ny * hy_v + nz * hz_v), 14.0) * 0.28

    shade = 0.42 + 0.64 * ndotl
    # Subtle quantize on diffuse for authentic Space Haven pixel-art crispness
    shade = np.round(shade * 7.0) / 7.0

    lit_r = cr * shade + spec + rim * 0.22
    lit_g = cg * shade + spec * 0.85 + rim * 0.07
    lit_b = cb * shade + spec * 0.75 + rim * 0.04

    # Blend emissive surfaces (eyes, fireballs, plasma, runes) at full vibrant brightness
    out_r = lit_r * (1.0 - em) + np.minimum(1.0, cr * 1.18 + 0.10) * em
    out_g = lit_g * (1.0 - em) + np.minimum(1.0, cg * 1.18 + 0.08) * em
    out_b = lit_b * (1.0 - em) + np.minimum(1.0, cb * 1.18 + 0.08) * em

    rgba = np.zeros((H, W, 4), dtype=np.uint8)
    rgba[hit, 0] = np.clip(out_r[hit] * 255.0, 0, 255).astype(np.uint8)
    rgba[hit, 1] = np.clip(out_g[hit] * 255.0, 0, 255).astype(np.uint8)
    rgba[hit, 2] = np.clip(out_b[hit] * 255.0, 0, 255).astype(np.uint8)
    rgba[hit, 3] = 255

    # Crisp 1-pixel dark pixel-art silhouette outline around non-hit neighbors
    padded = np.pad(hit, 1, mode="constant", constant_values=False)
    dilated = (
        padded[:-2, 1:-1] | padded[2:, 1:-1] |
        padded[1:-1, :-2] | padded[1:-1, 2:]
    )
    outline_mask = dilated & (~hit)
    rgba[outline_mask, 0] = outline_rgb[0]
    rgba[outline_mask, 1] = outline_rgb[1]
    rgba[outline_mask, 2] = outline_rgb[2]
    rgba[outline_mask, 3] = 235

    base_img = Image.fromarray(rgba, mode="RGBA")

    # Add soft emissive glow halo around glowing fire/plasma/eyes
    em_hit = hit & (em > 0.45)
    if np.any(em_hit):
        glow_arr = np.zeros((H, W, 4), dtype=np.uint8)
        glow_arr[em_hit, 0] = np.clip(cr[em_hit] * 255.0, 0, 255).astype(np.uint8)
        glow_arr[em_hit, 1] = np.clip(cg[em_hit] * 255.0, 0, 255).astype(np.uint8)
        glow_arr[em_hit, 2] = np.clip(cb[em_hit] * 255.0, 0, 255).astype(np.uint8)
        glow_arr[em_hit, 3] = 190
        glow_img = Image.fromarray(glow_arr, mode="RGBA").filter(ImageFilter.GaussianBlur(radius=2.2))
        comp = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        comp.alpha_composite(glow_img)
        comp.alpha_composite(base_img)
        return comp

    return base_img


# ==============================================================================
# SCULPTED 3D ANATOMICAL DOOM DEMON MODELS
# ==============================================================================
def build_imp_sdf(pose="walk1"):
    s = SDFScene()
    skin = (172, 82, 46)
    skin_dark = (122, 52, 30)
    bone = (238, 228, 206)
    eye = (255, 210, 40)
    fire_core = (255, 242, 130)
    fire_mid = (255, 118, 22)

    stride = 2.6 if pose == "walk1" else (-2.6 if pose == "walk2" else 1.5)
    # Muscular legs (left & right with alternating stride)
    s.tapered(-0.5 + stride, 3.4, 11.0, 1.5 + stride, 4.0, 5.5, 2.5, 2.0, skin)
    s.tapered(1.5 + stride, 4.0, 5.5, 0.5 + stride, 4.2, 0.8, 2.0, 1.6, skin_dark)
    s.tapered(-0.5 - stride, -3.4, 11.0, 1.5 - stride, -4.0, 5.5, 2.5, 2.0, skin)
    s.tapered(1.5 - stride, -4.0, 5.5, 0.5 - stride, -4.2, 0.8, 2.0, 1.6, skin_dark)

    # Pelvis, muscular waist & hunched ribcage
    s.ellipsoid(0.0, 0.0, 11.5, 3.6, 4.8, 3.2, skin_dark, k=1.2)
    s.ellipsoid(1.8, 0.0, 17.5, 4.6, 6.2, 5.2, skin, k=1.8)
    s.sphere(3.0, 2.6, 19.8, 3.2, skin, k=1.2)
    s.sphere(3.0, -2.6, 19.8, 3.2, skin, k=1.2)

    # Demon skull, brow & glowing fiery eyes + gaping mouth
    s.ellipsoid(4.2, 0.0, 25.0, 4.2, 3.8, 4.2, skin, k=1.0)
    s.tapered(6.2, 0.0, 23.2, 7.6, 0.0, 22.8, 2.4, 1.6, (70, 18, 16))
    s.sphere(7.6, 1.8, 25.8, 1.15, eye, emissive=True)
    s.sphere(7.6, -1.8, 25.8, 1.15, eye, emissive=True)

    # Iconic DOOM Imp bone spikes (shoulders, dorsal spine, crown, wrists)
    s.tapered(1.2, 6.2, 21.0, -2.2, 10.6, 27.5, 1.5, 0.25, bone, mirror=True)
    s.tapered(-1.8, 3.2, 19.5, -5.8, 5.2, 24.8, 1.2, 0.25, bone, mirror=True)
    s.tapered(-2.5, 0.0, 16.5, -6.2, 0.0, 20.5, 1.1, 0.25, bone)
    s.tapered(3.2, 2.4, 28.2, 2.0, 3.8, 32.2, 0.95, 0.2, bone, mirror=True)

    # Arms + conjured Hellfire
    if pose == "melee":
        s.tapered(2.5, 6.2, 20.0, 8.5, 7.2, 19.5, 2.2, 1.8, skin, k=0.8, mirror=True)
        s.tapered(8.5, 7.2, 19.5, 13.5, 4.5, 20.2, 1.8, 1.5, skin, k=0.6, mirror=True)
        # Huge blazing Hellfire orb hurled forward!
        s.sphere(15.2, 4.2, 20.5, 3.2, fire_mid, k=0.8, emissive=True)
        s.sphere(15.8, 4.2, 20.5, 1.9, fire_core, emissive=True)
        s.sphere(14.5, -4.2, 20.2, 2.6, fire_mid, emissive=True)
    else:
        s.tapered(2.0, 6.2, 20.0, 5.2, 7.8, 15.2, 2.2, 1.8, skin, k=0.8, mirror=True)
        s.tapered(5.2, 7.8, 15.2, 8.2, 6.8, 13.5, 1.7, 1.4, skin, mirror=True)
        s.sphere(9.0, 6.8, 13.5, 2.0, fire_mid, emissive=True)
        s.sphere(9.0, -6.8, 13.5, 1.8, fire_mid, emissive=True)

    return s


def build_pinky_sdf(pose="walk1"):
    s = SDFScene()
    pink = (218, 88, 128)
    pink_dark = (156, 52, 86)
    armor = (206, 186, 164)
    maw = (68, 10, 22)
    fang = (246, 240, 228)
    eye = (255, 225, 50)

    stride = 3.0 if pose == "walk1" else (-3.0 if pose == "walk2" else 2.2)
    lunge = 3.5 if pose == "melee" else 0.0

    # Powerful digitigrade hind haunches & stomping feet
    s.ellipsoid(-4.5 + stride * 0.5, 6.4, 11.5, 4.8, 3.4, 5.2, pink, k=1.2)
    s.tapered(-3.5 + stride, 6.8, 8.0, 0.5 + stride, 6.8, 1.2, 2.8, 2.4, pink_dark)
    s.ellipsoid(-4.5 - stride * 0.5, -6.4, 11.5, 4.8, 3.4, 5.2, pink, k=1.2)
    s.tapered(-3.5 - stride, -6.8, 8.0, 0.5 - stride, -6.8, 1.2, 2.8, 2.4, pink_dark)

    # Massive muscular barrel body + armored dorsal spine plates
    s.ellipsoid(-1.5 + lunge * 0.4, 0.0, 15.5, 10.2, 8.2, 7.5, pink, k=1.8)
    for k_idx, fx in enumerate((-7.0, -3.0, 1.0, 5.0)):
        s.ellipsoid(fx + lunge * 0.5, 0.0, 22.2 - k_idx * 0.3, 3.2, 5.2 - k_idx * 0.3, 2.4, armor, k=0.6)
        s.tapered(fx + lunge * 0.5, 0.0, 23.5, fx - 2.5 + lunge * 0.5, 0.0, 27.5 - k_idx * 0.5, 1.6, 0.3, armor)

    # Heavy battering-ram cranial bone shield
    s.ellipsoid(8.5 + lunge, 0.0, 18.8, 5.8, 7.4, 5.2, armor, k=0.8)
    # Cavernous fanged maw
    s.ellipsoid(9.5 + lunge, 0.0, 12.2, 5.6, 6.2, 4.4, maw)
    s.ellipsoid(8.2 + lunge, 0.0, 8.2, 4.8, 5.4, 2.2, pink_dark)

    # Sweeping side tusks & rows of white fangs
    s.tapered(10.5 + lunge, 6.4, 11.5, 16.8 + lunge, 8.8, 17.5, 1.8, 0.35, fang, mirror=True)
    for fy in (-3.6, -1.3, 1.3, 3.6):
        s.tapered(13.8 + lunge, fy, 14.8, 14.4 + lunge, fy, 12.2, 0.75, 0.2, fang)
        s.tapered(13.2 + lunge, fy, 9.2, 13.8 + lunge, fy, 11.4, 0.70, 0.2, fang)

    # Glowing fierce yellow eyes beneath armored brow
    s.sphere(13.2 + lunge, 4.4, 17.8, 1.25, eye, emissive=True)
    s.sphere(13.2 + lunge, -4.4, 17.8, 1.25, eye, emissive=True)

    # Muscular clawed fore-arms
    s.tapered(3.5 + lunge * 0.6, 7.8, 13.5, 9.5 + lunge, 8.8, 7.5, 2.4, 1.7, pink_dark, mirror=True)
    return s


def build_cacodemon_sdf(pose="walk1"):
    s = SDFScene()
    crimson = (212, 34, 46)
    crimson_top = (228, 52, 58)
    crimson_belly = (142, 18, 32)
    horn_base = (168, 58, 52)
    horn_tip = (242, 232, 210)
    eye_green = (52, 255, 96)
    pupil = (12, 42, 18)
    maw_violet = (120, 72, 255)
    maw_plasma = (90, 215, 255)

    bob = 1.4 if pose == "walk1" else (-1.0 if pose == "walk2" else 0.6)

    # Iconic bumpy spherical Cacodemon body!
    s.sphere(0.0, 0.0, 17.5 + bob, 11.8, crimson, bumps=0.55)
    s.ellipsoid(-0.5, 0.0, 22.5 + bob, 9.8, 9.8, 6.8, crimson_top, k=2.2)
    # Dangling underside flesh tendrils
    for tx, ty in ((-3.0, 3.5), (-3.0, -3.5), (1.5, 4.5), (1.5, -4.5), (-4.5, 0.0)):
        s.tapered(tx, ty, 7.5 + bob, tx - 1.5, ty * 1.1, 1.8 + bob, 1.6, 0.4, crimson_belly, k=0.6)

    # Crown of curved horns + cheek spikes
    s.tapered(2.5, 4.8, 26.2 + bob, 5.2, 8.4, 33.8 + bob, 2.2, 0.35, horn_tip, k=0.5, mirror=True)
    s.tapered(-2.5, 6.8, 24.5 + bob, -4.8, 11.0, 30.8 + bob, 2.0, 0.35, horn_tip, k=0.5, mirror=True)
    s.tapered(0.5, 0.0, 28.0 + bob, -1.2, 0.0, 34.8 + bob, 2.1, 0.35, horn_tip, k=0.5)
    s.tapered(4.2, 9.5, 14.5 + bob, 7.5, 13.2, 12.0 + bob, 1.6, 0.3, horn_base, mirror=True)

    # Giant single glowing emerald-green Cyclops Eye + vertical slit pupil
    s.ellipsoid(10.6, 0.0, 21.8 + bob, 2.4, 3.6, 3.2, eye_green, emissive=True)
    s.capsule(12.6, 0.0, 20.2 + bob, 12.6, 0.0, 23.4 + bob, 0.65, pupil)

    # Wide grinning electric blue-violet mouth + jagged white teeth!
    mouth_open = 1.4 if pose == "melee" else 0.0
    s.ellipsoid(9.4, 0.0, 12.8 + bob, 3.8, 7.2, 4.2 + mouth_open, maw_violet, emissive=True)
    if pose == "melee":
        s.sphere(12.2, 0.0, 12.8 + bob, 3.2, maw_plasma, emissive=True)

    for fy in (-5.0, -2.5, 0.0, 2.5, 5.0):
        s.tapered(11.4, fy, 16.5 + bob + mouth_open * 0.5, 11.8, fy, 14.0 + bob, 0.85, 0.2, horn_tip)
        s.tapered(11.0, fy, 9.2 + bob - mouth_open * 0.5, 11.5, fy, 11.4 + bob, 0.75, 0.2, horn_tip)

    return s


def build_baron_sdf(pose="walk1"):
    s = SDFScene()
    crimson = (196, 36, 42)
    crimson_chest = (216, 52, 54)
    satyr_fur = (76, 50, 42)
    hoof = (34, 28, 28)
    horn_dark = (52, 42, 38)
    horn_ivory = (224, 206, 172)
    hell_green = (52, 255, 92)
    hell_core = (205, 255, 210)

    stride = 2.8 if pose == "walk1" else (-2.8 if pose == "walk2" else 2.0)

    # Towering satyr legs & cloven hooves
    s.tapered(-0.5 + stride, 4.6, 15.5, 1.2 + stride, 5.0, 7.8, 3.4, 2.5, satyr_fur)
    s.tapered(1.2 + stride, 5.0, 7.8, 0.4 + stride, 5.0, 1.5, 2.4, 2.1, satyr_fur)
    s.ellipsoid(0.8 + stride, 5.0, 1.2, 2.6, 2.3, 1.4, hoof)

    s.tapered(-0.5 - stride, -4.6, 15.5, 1.2 - stride, -5.0, 7.8, 3.4, 2.5, satyr_fur)
    s.tapered(1.2 - stride, -5.0, 7.8, 0.4 - stride, -5.0, 1.5, 2.4, 2.1, satyr_fur)
    s.ellipsoid(0.8 - stride, -5.0, 1.2, 2.6, 2.3, 1.4, hoof)

    # Pelvis, sculpted abs & massive V-taper Baron chest/shoulders
    s.ellipsoid(0.0, 0.0, 16.5, 4.4, 5.8, 3.8, satyr_fur, k=1.2)
    s.ellipsoid(0.8, 0.0, 22.5, 5.0, 6.8, 5.2, crimson, k=1.8)
    s.ellipsoid(1.8, 0.0, 29.2, 6.0, 9.6, 6.2, crimson, k=2.0)
    # Sculpted pectoral plates
    s.ellipsoid(5.2, 3.4, 29.8, 2.6, 3.6, 2.8, crimson_chest, k=1.2)
    s.ellipsoid(5.2, -3.4, 29.8, 2.6, 3.6, 2.8, crimson_chest, k=1.2)
    # Massive deltoid shoulder muscles
    s.sphere(1.5, 9.8, 30.8, 4.2, crimson, k=1.5)
    s.sphere(1.5, -9.8, 30.8, 4.2, crimson, k=1.5)

    # Minotaur skull, snout, glowing green eyes & sweeping curved S-horns!
    s.ellipsoid(3.4, 0.0, 36.8, 4.6, 4.4, 4.8, crimson, k=1.0)
    s.tapered(5.5, 0.0, 35.2, 8.2, 0.0, 34.2, 3.0, 2.1, crimson_chest, k=0.6)
    s.sphere(7.5, 2.0, 37.6, 1.2, hell_green, emissive=True)
    s.sphere(7.5, -2.0, 37.6, 1.2, hell_green, emissive=True)

    # Curved 2-segment Minotaur Horns
    s.tapered(2.2, 3.8, 39.2, 1.5, 9.2, 41.5, 2.1, 1.5, horn_dark, mirror=True)
    s.tapered(1.5, 9.2, 41.5, 6.2, 10.6, 47.2, 1.5, 0.35, horn_ivory, mirror=True)

    # Huge muscular arms + blazing Emerald Hell-Plasma fists!
    if pose == "melee":
        s.tapered(2.0, 10.2, 30.2, 9.5, 10.8, 28.5, 3.4, 2.6, crimson, k=0.8, mirror=True)
        s.tapered(9.5, 10.8, 28.5, 15.8, 6.8, 28.0, 2.6, 2.2, crimson, k=0.8, mirror=True)
        s.sphere(17.5, 6.5, 28.2, 4.2, hell_green, k=1.0, emissive=True)
        s.sphere(18.2, 6.5, 28.2, 2.4, hell_core, emissive=True)
        s.sphere(17.5, -6.5, 28.2, 4.2, hell_green, k=1.0, emissive=True)
        s.sphere(18.2, -6.5, 28.2, 2.4, hell_core, emissive=True)
    else:
        s.tapered(1.5, 10.2, 30.2, 4.5, 11.6, 22.8, 3.4, 2.6, crimson, k=0.8, mirror=True)
        s.tapered(4.5, 11.6, 22.8, 8.2, 10.2, 18.2, 2.6, 2.2, crimson, mirror=True)
        s.sphere(9.2, 10.0, 17.8, 3.0, hell_green, emissive=True)
        s.sphere(9.6, 10.0, 17.8, 1.6, hell_core, emissive=True)
        s.sphere(9.2, -10.0, 17.8, 3.0, hell_green, emissive=True)
        s.sphere(9.6, -10.0, 17.8, 1.6, hell_core, emissive=True)

    return s


def build_gore_nest_sdf():
    s = SDFScene()
    flesh_dark = (118, 16, 26)
    flesh_mid = (168, 28, 38)
    bone = (232, 218, 194)
    core_red = (255, 68, 18)
    core_gold = (255, 215, 75)

    # Organic mound of writhing flesh roots & skulls
    s.ellipsoid(0.0, 0.0, 5.5, 16.5, 16.5, 5.5, flesh_dark, k=2.0)
    s.ellipsoid(0.0, 0.0, 10.5, 12.5, 12.5, 6.5, flesh_mid, k=2.5)
    for k in range(6):
        ang = math.radians(k * 60.0 + 15.0)
        ca, sa = math.cos(ang), math.sin(ang)
        # Flesh root
        s.tapered(ca * 8.0, sa * 8.0, 8.0, ca * 18.5, sa * 18.5, 1.5, 3.2, 1.0, flesh_mid, k=1.5)
        # Giant curved ivory rib-bone clawing around the floating Argent Core
        s.tapered(ca * 12.5, sa * 12.5, 7.5, ca * 15.5, sa * 15.5, 19.5, 2.2, 1.5, bone)
        s.tapered(ca * 15.5, sa * 15.5, 19.5, ca * 9.0, sa * 9.0, 30.5, 1.5, 0.35, bone)

    # Floating incandescent Argent Hell-Core sphere in the center
    s.sphere(0.0, 0.0, 21.5, 7.8, core_red, bumps=0.35, emissive=True)
    s.sphere(0.0, 0.0, 21.5, 4.8, core_gold, emissive=True)
    return s


def build_hell_portal_sdf():
    s = SDFScene()
    obsidian = (46, 26, 38)
    brimstone = (92, 22, 32)
    vortex_outer = (215, 32, 78)
    vortex_mid = (255, 98, 24)
    vortex_core = (255, 238, 165)

    # Scorched brimstone threshold slab
    s.ellipsoid(0.0, 0.0, 3.5, 13.5, 15.5, 3.5, brimstone, k=1.5)

    # Jagged Obsidian Dimensional Archway pillars & crown
    s.tapered(-1.5, 12.5, 3.0, 0.0, 14.2, 22.0, 3.2, 2.4, obsidian, mirror=True)
    s.tapered(0.0, 14.2, 22.0, 0.5, 8.5, 35.5, 2.4, 1.6, obsidian, mirror=True)
    s.tapered(0.5, 8.5, 35.5, 0.0, 0.0, 38.5, 1.8, 1.5, obsidian, mirror=True)
    # Jagged outer obsidian spikes
    s.tapered(0.0, 14.0, 16.0, 0.0, 18.5, 21.0, 1.6, 0.3, brimstone, mirror=True)
    s.tapered(0.0, 11.0, 30.0, 0.0, 15.2, 35.5, 1.4, 0.3, brimstone, mirror=True)

    # Blazing dimensional rift tear suspended inside the archway!
    s.ellipsoid(0.5, 0.0, 20.5, 3.2, 10.5, 15.2, vortex_outer, emissive=True)
    s.ellipsoid(1.4, 0.0, 20.5, 2.6, 7.6, 11.5, vortex_mid, emissive=True)
    s.ellipsoid(2.2, 0.0, 20.5, 2.0, 4.2, 7.2, vortex_core, emissive=True)
    return s


def build_corpse_sdf(primary_col, accent_col, gore_col=(135, 16, 24)):
    s = SDFScene()
    s.ellipsoid(0.0, 0.0, 1.6, 12.5, 10.5, 1.5, gore_col, k=1.5)
    s.ellipsoid(-1.5, 1.0, 4.2, 8.5, 6.2, 3.8, primary_col, k=1.4)
    s.tapered(3.5, 3.5, 3.5, 9.5, 6.0, 1.8, 2.2, 1.2, primary_col, k=0.8)
    s.tapered(-4.5, -3.5, 3.5, -10.0, -5.5, 1.8, 2.2, 1.2, primary_col, k=0.8)
    s.tapered(0.5, 2.5, 6.5, 2.5, 4.5, 10.2, 1.2, 0.25, accent_col)
    s.tapered(-2.5, -1.5, 6.2, -4.5, -3.0, 9.8, 1.1, 0.25, accent_col)
    return s


def extract_emissive_overlay(img, min_brightness=175):
    arr = np.array(img)
    r, g, b, a = arr[:, :, 0], arr[:, :, 1], arr[:, :, 2], arr[:, :, 3]
    lum = np.maximum(r, np.maximum(g, b))
    sat = lum.astype(np.int16) - np.minimum(r, np.minimum(g, b)).astype(np.int16)
    mask = (a > 40) & (lum >= min_brightness) & (sat >= 55)
    out = np.zeros_like(arr)
    out[mask] = arr[mask]
    return Image.fromarray(out, mode="RGBA").filter(ImageFilter.GaussianBlur(radius=0.6))


def draw_pentagram_overlay(img, cx, cy, rx, ry, col_outer=(255, 72, 18, 235), col_inner=(255, 232, 135, 255)):
    d = ImageDraw.Draw(img)
    d.ellipse((cx - rx, cy - ry, cx + rx, cy + ry), outline=col_outer, width=2)
    pts = []
    for k in range(5):
        ang = math.radians(-90.0 + k * 144.0)
        pts.append((cx + (rx - 2) * math.cos(ang), cy + (ry - 2) * math.sin(ang)))
    d.line(pts + [pts[0]], fill=col_inner, width=1)


def generate_floor_infestation_sprites():
    # 1) Isometric Floor Hell Pentagram Rune (64x36 base + 64x36 full-lit)
    W, H = 64, 36
    base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    lit = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    db = ImageDraw.Draw(base)
    dl = ImageDraw.Draw(lit)

    # Charred obsidian & blood-gore isometric floor patch
    db.ellipse((3, 2, 61, 34), fill=(36, 10, 14, 215), outline=(18, 5, 8, 235), width=1)
    db.ellipse((8, 5, 56, 31), fill=(98, 14, 20, 225))

    for d in (db, dl):
        d.ellipse((8, 5, 56, 31), outline=(235, 54, 18, 245), width=2)
        d.ellipse((13, 8, 51, 28), outline=(255, 138, 28, 225), width=1)
        pts = []
        for k in range(5):
            ang = math.radians(-90.0 + k * 144.0)
            pts.append((32 + 21 * math.cos(ang), 18 + 11 * math.sin(ang)))
        d.line(pts + [pts[0]], fill=(255, 220, 105, 250), width=2)

    lit = lit.filter(ImageFilter.GaussianBlur(radius=0.5))
    base.save(os.path.join(OUT_DIR, "doom_hell_pentagram.png"))
    lit.save(os.path.join(OUT_DIR, "doom_hell_pentagram_lit.png"))

    # 2) Shattered Basalt & Molten Magma Fissures Floor Patch (64x36 base + lit)
    mag_base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    mag_lit = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dmb = ImageDraw.Draw(mag_base)
    dml = ImageDraw.Draw(mag_lit)
    # Irregular scorched obsidian crust polygon in 2:1 isometric diamond footprint
    crust_poly = [(32, 3), (56, 12), (60, 19), (51, 29), (31, 34), (11, 28), (5, 18), (13, 9)]
    dmb.polygon(crust_poly, fill=(34, 14, 18, 225), outline=(16, 6, 8, 240))
    dmb.polygon([(32, 6), (51, 14), (53, 19), (46, 26), (31, 30), (16, 25), (11, 18), (18, 11)], fill=(58, 18, 20, 230))
    # Branching incandescent lava cracks
    fissures = [
        [(13, 18), (24, 16), (32, 19), (43, 15), (52, 18)],
        [(32, 19), (29, 25), (34, 30)],
        [(24, 16), (20, 10)],
        [(43, 15), (46, 10)],
    ]
    for seg in fissures:
        for d in (dmb, dml):
            d.line(seg, fill=(235, 58, 14, 245), width=3)
            d.line(seg, fill=(255, 195, 55, 255), width=1)
    # Glowing lava embers
    for ex, ey in [(24, 16), (32, 19), (43, 15), (29, 25), (18, 22), (46, 22)]:
        dmb.ellipse((ex - 1, ey - 1, ex + 1, ey + 1), fill=(255, 235, 120, 255))
        dml.ellipse((ex - 1, ey - 1, ex + 1, ey + 1), fill=(255, 235, 120, 255))
    mag_lit = mag_lit.filter(ImageFilter.GaussianBlur(radius=0.5))
    mag_base.save(os.path.join(OUT_DIR, "doom_hell_floor_magma.png"))
    mag_lit.save(os.path.join(OUT_DIR, "doom_hell_floor_magma_lit.png"))

    # 3) Sculpted 3D SDF DOOM Flesh Tendrils, Rib-Bones & Argent Pustules Floor Carpet (66x40 base + lit)
    flesh_s = SDFScene()
    flesh_s.ellipsoid(0.0, 0.0, 1.4, 17.5, 16.5, 1.5, (108, 12, 20), k=1.8)
    flesh_s.ellipsoid(1.5, -1.0, 2.5, 12.0, 11.5, 2.2, (158, 22, 32), k=2.0)
    for k in range(5):
        ang = math.radians(k * 72.0 + 20.0)
        ca, sa = math.cos(ang), math.sin(ang)
        flesh_s.tapered(ca * 3.0, sa * 3.0, 2.4, ca * 18.5, sa * 18.5, 0.8, 2.6, 0.8, (142, 18, 28), k=1.4)
        # Small curved ivory rib bone jutting from the crimson flesh
        flesh_s.tapered(ca * 8.5, sa * 8.5, 1.8, ca * 10.5, sa * 10.5, 7.2, 1.1, 0.25, (228, 214, 190))
    # Glowing orange Argent Hell-pustules
    flesh_s.sphere(2.5, 3.0, 3.8, 2.0, (255, 92, 18), emissive=True)
    flesh_s.sphere(-3.5, -2.5, 3.5, 1.7, (255, 128, 28), emissive=True)
    flesh_s.sphere(4.5, -4.0, 3.2, 1.4, (255, 195, 65), emissive=True)
    flesh_img = render_sdf_isometric(flesh_s, -135.0, 66, 46, scale=0.98, cy_ratio=0.46)
    flesh_lit = extract_emissive_overlay(flesh_img, min_brightness=165)
    flesh_img.save(os.path.join(OUT_DIR, "doom_hell_floor_flesh.png"))
    flesh_lit.save(os.path.join(OUT_DIR, "doom_hell_floor_flesh_lit.png"))

    # 4) Demonic Blood-Rune Slayer Sigil Patch (64x36 base + lit)
    rune_base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    rune_lit = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    drb = ImageDraw.Draw(rune_base)
    drl = ImageDraw.Draw(rune_lit)
    drb.ellipse((6, 4, 58, 32), fill=(68, 8, 14, 210))
    drb.ellipse((12, 7, 52, 29), fill=(116, 12, 20, 225))
    # Angular DOOM Slayer / Hell geometric rune mark in crimson-gold
    rune_strokes = [
        [(22, 11), (32, 27), (42, 11)],
        [(18, 16), (46, 16)],
        [(32, 9), (32, 21)],
        [(21, 23), (26, 19)],
        [(43, 23), (38, 19)],
    ]
    for seg in rune_strokes:
        drb.line(seg, fill=(255, 64, 20, 245), width=3)
        drb.line(seg, fill=(255, 212, 92, 255), width=1)
        drl.line(seg, fill=(255, 82, 24, 240), width=2)
        drl.line(seg, fill=(255, 225, 115, 255), width=1)
    drb.ellipse((9, 6, 55, 30), outline=(195, 32, 22, 220), width=1)
    drl.ellipse((9, 6, 55, 30), outline=(225, 48, 24, 185), width=1)
    rune_lit = rune_lit.filter(ImageFilter.GaussianBlur(radius=0.5))
    rune_base.save(os.path.join(OUT_DIR, "doom_hell_floor_runes.png"))
    rune_lit.save(os.path.join(OUT_DIR, "doom_hell_floor_runes_lit.png"))

    # 5) Sculpted Hell Skull & Brimstone Totem (54x66 base + lit)
    totem_s = SDFScene()
    totem_s.ellipsoid(0.0, 0.0, 3.5, 9.5, 9.5, 3.5, (118, 18, 26), k=1.5)
    totem_s.tapered(0.0, 0.0, 3.0, -1.0, 0.0, 22.0, 4.2, 2.6, (72, 22, 28), k=1.2)
    totem_s.tapered(1.0, 4.5, 4.0, 3.5, 7.5, 16.0, 1.6, 0.3, (226, 212, 188), mirror=True)
    # Demon skull perched on top with glowing Argent eyes
    totem_s.ellipsoid(1.5, 0.0, 25.5, 4.5, 4.0, 4.6, (232, 220, 198), k=0.6)
    totem_s.tapered(1.0, 3.5, 28.0, 3.5, 7.8, 33.5, 1.3, 0.25, (215, 198, 168), mirror=True)
    totem_s.sphere(5.2, 1.7, 26.0, 1.15, (255, 115, 20), emissive=True)
    totem_s.sphere(5.2, -1.7, 26.0, 1.15, (255, 115, 20), emissive=True)

    totem_img = render_sdf_isometric(totem_s, -135.0, 54, 68, scale=1.02, cy_ratio=0.66)
    totem_lit = extract_emissive_overlay(totem_img, min_brightness=170)
    totem_img.save(os.path.join(OUT_DIR, "doom_hell_totem.png"))
    totem_lit.save(os.path.join(OUT_DIR, "doom_hell_totem_lit.png"))

    # 6) Sculpted 3D Obsidian & Bone Hellfire Brazier / Altar (58x70 base + lit)
    braz_s = SDFScene()
    braz_s.ellipsoid(0.0, 0.0, 3.2, 10.5, 10.5, 3.2, (52, 20, 28), k=1.2)
    braz_s.tapered(0.0, 0.0, 3.0, 0.0, 0.0, 16.5, 5.2, 3.6, (38, 16, 24), k=1.0)
    braz_s.ellipsoid(0.0, 0.0, 18.0, 8.8, 8.8, 3.6, (64, 24, 32), k=0.8)
    for k in range(4):
        ang = math.radians(k * 90.0 + 45.0)
        ca, sa = math.cos(ang), math.sin(ang)
        braz_s.tapered(ca * 6.8, sa * 6.8, 17.0, ca * 9.8, sa * 9.8, 25.5, 1.5, 0.3, (226, 212, 186))
    # Roaring Hellfire column inside the obsidian bowl
    braz_s.sphere(0.0, 0.0, 21.5, 5.6, (245, 62, 16), bumps=0.45, emissive=True)
    braz_s.tapered(0.0, 0.0, 21.5, 0.0, 0.0, 32.5, 4.4, 0.8, (255, 138, 24), k=1.2, emissive=True)
    braz_s.tapered(0.5, 0.0, 21.0, 0.5, 0.0, 28.5, 2.6, 0.5, (255, 238, 135), emissive=True)

    braz_img = render_sdf_isometric(braz_s, -135.0, 58, 70, scale=1.02, cy_ratio=0.66)
    braz_lit = extract_emissive_overlay(braz_img, min_brightness=165)
    braz_img.save(os.path.join(OUT_DIR, "doom_hell_brazier.png"))
    braz_lit.save(os.path.join(OUT_DIR, "doom_hell_brazier_lit.png"))


def generate_projectiles():
    # 1) Imp Hellfire Ball (28x28)
    s_imp = SDFScene()
    s_imp.sphere(0.0, 0.0, 14.0, 6.2, (255, 92, 16), bumps=0.45, emissive=True)
    s_imp.sphere(1.2, 0.0, 14.5, 3.8, (255, 238, 125), emissive=True)
    s_imp.tapered(-2.0, 0.0, 14.0, -9.5, 0.0, 14.0, 4.2, 0.6, (235, 58, 14), k=1.0, emissive=True)
    render_sdf_isometric(s_imp, -45.0, 28, 28, scale=1.0, cy_ratio=0.54).save(
        os.path.join(OUT_DIR, "doom_imp_fireball.png")
    )

    # 2) Cacodemon Crimson-Electric Plasma Orb (30x30)
    s_caco = SDFScene()
    s_caco.sphere(0.0, 0.0, 15.0, 6.8, (225, 28, 92), bumps=0.5, emissive=True)
    s_caco.sphere(0.8, 0.8, 15.5, 4.5, (110, 155, 255), emissive=True)
    s_caco.sphere(1.4, 0.0, 15.5, 2.5, (240, 250, 255), emissive=True)
    render_sdf_isometric(s_caco, -45.0, 30, 30, scale=1.0, cy_ratio=0.54).save(
        os.path.join(OUT_DIR, "doom_caco_plasma.png")
    )

    # 3) Baron Emerald Hell-Plasma Comet (32x32)
    s_baron = SDFScene()
    s_baron.sphere(0.5, 0.0, 15.0, 7.0, (42, 245, 88), bumps=0.45, emissive=True)
    s_baron.sphere(1.8, 0.0, 15.5, 4.2, (215, 255, 220), emissive=True)
    s_baron.tapered(-2.0, 0.0, 15.0, -10.5, 0.0, 15.0, 4.8, 0.8, (24, 185, 62), k=1.2, emissive=True)
    render_sdf_isometric(s_baron, -45.0, 32, 32, scale=1.0, cy_ratio=0.54).save(
        os.path.join(OUT_DIR, "doom_baron_plasma.png")
    )

    # 4) Cross-Ship Hell Rift Space Bolt (48x48) + Tactical Map Pentagram Icon (26x26)
    s_rift = SDFScene()
    s_rift.sphere(0.0, 0.0, 16.0, 10.5, (205, 24, 58), bumps=0.6, emissive=True)
    s_rift.sphere(0.0, 0.0, 16.0, 7.2, (255, 118, 24), emissive=True)
    s_rift.sphere(0.0, 0.0, 16.0, 4.2, (255, 245, 175), emissive=True)
    rift_img = render_sdf_isometric(s_rift, -135.0, 48, 48, scale=1.05, cy_ratio=0.52)
    draw_pentagram_overlay(rift_img, 24, 24, 13, 13)
    rift_img.save(os.path.join(OUT_DIR, "doom_hellrift_space_orb.png"))

    ticon = Image.new("RGBA", (26, 26), (0, 0, 0, 0))
    dti = ImageDraw.Draw(ticon)
    dti.ellipse((2, 2, 24, 24), fill=(138, 14, 28, 245), outline=(255, 118, 28, 255), width=2)
    pts = []
    for k in range(5):
        ang = math.radians(-90.0 + k * 144.0)
        pts.append((13 + 8 * math.cos(ang), 13 + 8 * math.sin(ang)))
    dti.line(pts + [pts[0]], fill=(255, 236, 130, 255), width=1)
    ticon.save(os.path.join(OUT_DIR, "doom_hellrift_tactical.png"))


def main():
    demon_configs = [
        ("imp", build_imp_sdf, 58, 64, 1.02, 0.70, (165, 78, 44), (235, 224, 202)),
        ("pinky", build_pinky_sdf, 70, 68, 1.00, 0.68, (212, 84, 124), (206, 186, 164)),
        ("caco", build_cacodemon_sdf, 68, 70, 1.00, 0.70, (206, 32, 44), (238, 228, 206)),
        ("baron", build_baron_sdf, 78, 88, 0.96, 0.73, (192, 34, 40), (52, 255, 92)),
    ]

    datasheets = {}
    for name, builder_fn, w, h, sc, cy_r, col_body, col_acc in demon_configs:
        m_w1 = builder_fn("walk1")
        m_w2 = builder_fn("walk2")
        m_atk = builder_fn("melee")

        for d_suffix, ang in DEMON_DIRS:
            im_w1 = render_sdf_isometric(m_w1, ang, w, h, scale=sc, cy_ratio=cy_r)
            im_w2 = render_sdf_isometric(m_w2, ang, w, h, scale=sc, cy_ratio=cy_r)
            im_atk = render_sdf_isometric(m_atk, ang, w, h, scale=sc, cy_ratio=cy_r)

            # Frame 1 & Frame 2 stride sprites + compatibility alias
            im_w1.save(os.path.join(OUT_DIR, f"doom_{name}_walk_{d_suffix}.png"))
            im_w2.save(os.path.join(OUT_DIR, f"doom_{name}_walk2_{d_suffix}.png"))
            im_atk.save(os.path.join(OUT_DIR, f"doom_{name}_melee_{d_suffix}.png"))

        # High-detail front-three-quarter Datasheet portrait (96x96)
        ds = render_sdf_isometric(m_atk, -152.0, 96, 96, scale=sc * 1.12, cy_ratio=0.70)
        ds.save(os.path.join(OUT_DIR, f"doom_{name}_datasheet.png"))
        datasheets[name] = ds

        # Sculpted 3D Corpse sprite
        corpse_sdf = build_corpse_sdf(col_body, col_acc)
        corpse_im = render_sdf_isometric(corpse_sdf, -135.0, min(72, w + 4), 44, scale=1.05, cy_ratio=0.62)
        corpse_im.save(os.path.join(OUT_DIR, f"doom_{name}_corpse.png"))

    # Gore Nest (86x86)
    nest_sdf = build_gore_nest_sdf()
    nest_base = render_sdf_isometric(nest_sdf, -135.0, 86, 86, scale=1.05, cy_ratio=0.68)
    draw_pentagram_overlay(nest_base, 43, 28, 11, 10)
    nest_lit = extract_emissive_overlay(nest_base, min_brightness=165)
    nest_base.save(os.path.join(OUT_DIR, "doom_gorenest_idle.png"))
    nest_base.save(os.path.join(OUT_DIR, "doom_gorenest_datasheet.png"))
    nest_lit.save(os.path.join(OUT_DIR, "doom_gorenest_lit.png"))

    nest_corpse = render_sdf_isometric(build_corpse_sdf((128, 20, 28), (225, 212, 188)), -135.0, 74, 44, scale=1.05, cy_ratio=0.62)
    nest_corpse.save(os.path.join(OUT_DIR, "doom_gorenest_corpse.png"))

    # Hell Rift Portal (80x88)
    portal_sdf = build_hell_portal_sdf()
    portal_base = render_sdf_isometric(portal_sdf, -135.0, 80, 88, scale=1.04, cy_ratio=0.70)
    draw_pentagram_overlay(portal_base, 40, 35, 9, 13, col_outer=(195, 85, 255, 225), col_inner=(255, 240, 170, 245))
    portal_lit = extract_emissive_overlay(portal_base, min_brightness=160)
    portal_base.save(os.path.join(OUT_DIR, "doom_hellportal_idle.png"))
    portal_base.save(os.path.join(OUT_DIR, "doom_hellportal_datasheet.png"))
    portal_lit.save(os.path.join(OUT_DIR, "doom_hellportal_lit.png"))

    portal_corpse = render_sdf_isometric(build_corpse_sdf((58, 24, 38), (165, 48, 72)), -135.0, 68, 42, scale=1.0, cy_ratio=0.62)
    portal_corpse.save(os.path.join(OUT_DIR, "doom_hellportal_corpse.png"))

    # Floor Infestation Pentagram & Skull Totem + Projectiles
    generate_floor_infestation_sprites()
    generate_projectiles()

    # Showcase Mod Manager Preview Banner (400x225)
    prev = Image.new("RGBA", (400, 225), (14, 4, 8, 255))
    dp = ImageDraw.Draw(prev)
    for r in range(165, 10, -12):
        t = (165 - r) / 155.0
        cr = int(20 + 118 * (t ** 1.3))
        cg = int(4 + 24 * (t ** 1.6))
        cb = int(8 + 18 * t)
        dp.ellipse((200 - r * 1.38, 120 - r * 0.82, 200 + r * 1.38, 120 + r * 0.82), fill=(cr, cg, cb, 255))

    # Subtle large background Hell Pentagram
    draw_pentagram_overlay(prev, 200, 116, 92, 68, col_outer=(165, 32, 22, 160), col_inner=(215, 68, 24, 130))
    dp.rounded_rectangle((5, 5, 394, 219), radius=10, outline=(255, 92, 28, 255), width=3)

    # Arrange Portal + Gore Nest + All 4 Sculpted DOOM Demons!
    prev.alpha_composite(portal_base.resize((94, 102), Image.Resampling.LANCZOS), (18, 22))
    prev.alpha_composite(nest_base.resize((108, 102), Image.Resampling.LANCZOS), (146, 58))
    prev.alpha_composite(datasheets["baron"].resize((118, 118), Image.Resampling.LANCZOS), (252, 24))
    prev.alpha_composite(datasheets["caco"].resize((96, 96), Image.Resampling.LANCZOS), (76, 38))
    prev.alpha_composite(datasheets["pinky"].resize((96, 96), Image.Resampling.LANCZOS), (28, 118))
    prev.alpha_composite(datasheets["imp"].resize((92, 92), Image.Resampling.LANCZOS), (294, 122))

    orb_im = Image.open(os.path.join(OUT_DIR, "doom_hellrift_space_orb.png"))
    prev.alpha_composite(orb_im, (196, 14))

    prev.save(os.path.join(MOD_DIR, "preview.png"))
    prev.save(os.path.join(PROJECT_ROOT, "preview.png"))
    print("  -> 93 sprites PNG isometricos SDF de alta definicao + preview.png gerados com sucesso!")


if __name__ == "__main__":
    main()
