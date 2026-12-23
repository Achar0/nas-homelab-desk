package it.achar0.desk.ui

import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ShaderBrush
import it.achar0.desk.Sky
import org.intellij.lang.annotations.Language

private const val FRAME_INTERVAL_NS = 33_333_333L   // ≤ 30 fps
private const val WRAP_NS = 3_600_000_000_000L      // 1 h (exact multiple of 12 s thunder cycle)
private const val SKY_ALPHA = 0.28f                 // ≤ 0.30 max strength

@Language("AGSL")
private const val NOISE_HELPERS = """
uniform float2 resolution;
uniform float time;
uniform float night;

float hash21(float2 p) {
  float3 p3 = fract(float3(p.x, p.y, p.x) * 0.1031);
  p3 += dot(p3, float3(p3.y + 33.33, p3.z + 33.33, p3.x + 33.33));
  return fract((p3.x + p3.y) * p3.z);
}

float vnoise(float2 p) {
  float2 i = floor(p);
  float2 f = fract(p);
  float2 u = f * f * (3.0 - 2.0 * f);
  float a = hash21(i);
  float b = hash21(i + float2(1.0, 0.0));
  float c = hash21(i + float2(0.0, 1.0));
  float d = hash21(i + float2(1.0, 1.0));
  return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}
"""

@Language("AGSL")
private const val CLEAR_DAY_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float aspect = res.x / res.y;
  float2 delta = float2((uv.x - 0.86) * aspect, uv.y - 0.12);
  float d = length(delta);
  float breath = 0.88 + 0.12 * sin(time * 0.55);
  float core = exp(-d * d * 2.2) * breath;
  float halo = exp(-d * 1.35) * (0.52 + 0.08 * sin(time * 0.55));
  float wash = exp(-uv.y * 2.0) * 0.32;
  float3 col = float3(1.0, 0.74, 0.34) * core +
    float3(0.95, 0.58, 0.24) * (halo * 0.45) +
    float3(0.24, 0.52, 0.92) * wash;
  col = clamp(col * (1.0 - 0.5 * night), 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

@Language("AGSL")
private const val CLEAR_NIGHT_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float3 col = float3(0.04, 0.08, 0.20) * (1.0 - 0.55 * uv.y) * (0.5 + 0.5 * night);
  for (int i = 0; i < 2; i++) {
    float fi = float(i);
    float cellSize = 46.0 + fi * 26.0;
    float2 p = (fragCoord + float2(fi * 137.0, fi * 89.0)) / cellSize;
    float2 id = floor(p);
    float2 gv = fract(p);
    float h = hash21(id + float2(fi * 19.0, fi * 31.0));
    if (h > 0.84) {
      float h2 = fract(h * 17.31);
      float h3 = fract(h * 43.17);
      float2 starPos = float2(0.2 + 0.6 * h2, 0.2 + 0.6 * h3);
      float distPx = length(gv - starPos) * cellSize;
      float radius = 1.3 + 0.9 * h2;
      float star = smoothstep(radius, 0.15, distPx);
      float twinkle = 0.35 + 0.65 * (0.5 + 0.5 * sin(time * (0.65 + h3 * 1.1) + h * 62.83));
      float3 tint = mix(float3(0.72, 0.84, 1.0), float3(1.0, 0.95, 0.88), h2);
      col += tint * (star * twinkle * 0.95);
    }
  }
  col = clamp(col, 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

@Language("AGSL")
private const val CLOUDS_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float2 p = float2(uv.x * (res.x / res.y) * 1.8 + time * 0.03, uv.y * 2.2);
  float n = 0.0;
  float amp = 0.55;
  for (int i = 0; i < 3; i++) {
    n += amp * vnoise(p);
    p = p * 2.03 + float2(time * 0.012, 1.7);
    amp *= 0.5;
  }
  float clouds = smoothstep(0.36, 0.84, n) * (1.0 - 0.35 * uv.y);
  float3 baseSky = mix(float3(0.14, 0.22, 0.34), float3(0.04, 0.06, 0.12), night) * (1.0 - 0.5 * uv.y);
  float3 cloudCol = mix(float3(0.62, 0.71, 0.84), float3(0.22, 0.28, 0.40), night);
  float3 col = clamp(baseSky + cloudCol * clouds, 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

@Language("AGSL")
private const val FOG_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float haze = 0.0;
  for (int i = 0; i < 3; i++) {
    float fi = float(i);
    float dir = 1.0;
    if (i == 1) {
      dir = -1.0;
    }
    float speed = (0.018 + 0.008 * fi) * dir;
    float2 p = float2(uv.x * 1.4 + time * speed + fi * 3.1, uv.y * (3.2 + fi * 1.6) + fi * 1.9);
    haze += vnoise(p) * (0.42 - 0.08 * fi);
  }
  float envelope = smoothstep(0.0, 0.22, uv.y) * smoothstep(1.05, 0.18, uv.y);
  float mist = smoothstep(0.25, 0.85, haze) * (0.35 + 0.65 * envelope);
  float3 fogCol = mix(float3(0.56, 0.62, 0.69), float3(0.22, 0.26, 0.33), night);
  float3 col = clamp(fogCol * mist, 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

@Language("AGSL")
private const val RAIN_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float3 col = mix(float3(0.12, 0.18, 0.28), float3(0.05, 0.08, 0.14), night) * (1.0 - 0.65 * uv.y);
  float3 streakCol = mix(float3(0.46, 0.66, 0.88), float3(0.28, 0.44, 0.66), night);
  for (int i = 0; i < 3; i++) {
    float fi = float(i);
    float colW = 18.0 + fi * 9.0;
    float period = 190.0 + fi * 70.0;
    float speed = 420.0 + fi * 140.0;
    float slantX = fragCoord.x + fragCoord.y * 0.20 + fi * 53.0;
    float colId = floor(slantX / colW);
    float h = hash21(float2(colId, fi * 17.0 + 3.0));
    if (h > 0.42) {
      float fx = abs(fract(slantX / colW) - 0.5) * colW;
      float fy = fract((fragCoord.y - time * speed * (0.85 + 0.3 * h)) / period + h * 7.13);
      float thin = smoothstep(1.35, 0.2, fx);
      float tail = smoothstep(0.0, 0.05, fy) * smoothstep(0.34, 0.05, fy);
      col += streakCol * (thin * tail * (0.55 - 0.10 * fi));
    }
  }
  col = clamp(col, 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

@Language("AGSL")
private const val THUNDER_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float3 col = mix(float3(0.10, 0.14, 0.24), float3(0.04, 0.06, 0.12), night) * (1.0 - 0.65 * uv.y);
  float3 streakCol = mix(float3(0.46, 0.66, 0.88), float3(0.28, 0.44, 0.66), night);
  for (int i = 0; i < 3; i++) {
    float fi = float(i);
    float colW = 18.0 + fi * 9.0;
    float period = 190.0 + fi * 70.0;
    float speed = 440.0 + fi * 145.0;
    float slantX = fragCoord.x + fragCoord.y * 0.20 + fi * 53.0;
    float colId = floor(slantX / colW);
    float h = hash21(float2(colId, fi * 17.0 + 3.0));
    if (h > 0.40) {
      float fx = abs(fract(slantX / colW) - 0.5) * colW;
      float fy = fract((fragCoord.y - time * speed * (0.85 + 0.3 * h)) / period + h * 7.13);
      float thin = smoothstep(1.35, 0.2, fx);
      float tail = smoothstep(0.0, 0.05, fy) * smoothstep(0.34, 0.05, fy);
      col += streakCol * (thin * tail * (0.55 - 0.10 * fi));
    }
  }
  float cycle = fract(time / 12.0) * 12.0;
  float dt = (cycle - 2.0) / 0.075;
  float flash = exp(-dt * dt * 2.5) * 0.36;
  col += float3(0.68, 0.78, 0.98) * (flash * (1.0 - 0.45 * uv.y));
  col = clamp(col, 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

@Language("AGSL")
private const val SNOW_AGSL = NOISE_HELPERS + """
half4 main(float2 fragCoord) {
  float2 res = max(resolution, float2(1.0, 1.0));
  float2 uv = fragCoord / res;
  float3 col = mix(float3(0.12, 0.17, 0.26), float3(0.05, 0.08, 0.14), night) * (1.0 - 0.6 * uv.y);
  float3 flakeCol = mix(float3(0.84, 0.91, 1.0), float3(0.56, 0.68, 0.88), night);
  for (int i = 0; i < 3; i++) {
    float fi = float(i);
    float cellSize = 38.0 + fi * 18.0;
    float speed = 30.0 + fi * 14.0;
    float2 p = float2(fragCoord.x + fi * 71.0, fragCoord.y - time * speed + fi * 43.0) / cellSize;
    float2 id = floor(p);
    float2 gv = fract(p);
    float h = hash21(id + float2(fi * 13.0, fi * 29.0));
    if (h > 0.45) {
      float h2 = fract(h * 19.7);
      float sway = sin(time * (0.85 + 0.5 * h2) + h * 31.4) * 0.16;
      float2 center = float2(0.5 + (h2 - 0.5) * 0.36 + sway, 0.3 + 0.4 * fract(h * 37.3));
      float distPx = length(gv - center) * cellSize;
      float r = 2.0 + 1.4 * h2 - 0.3 * fi;
      float flake = smoothstep(r, r * 0.2, distPx);
      col += flakeCol * (flake * (0.75 - 0.15 * fi));
    }
  }
  col = clamp(col, 0.0, 1.0);
  return half4(half(col.x), half(col.y), half(col.z), half(1.0));
}
"""

private fun shaderSource(sky: Sky, clearNight: Boolean): String = when (sky) {
  Sky.CLEAR -> if (clearNight) CLEAR_NIGHT_AGSL else CLEAR_DAY_AGSL
  Sky.CLOUDS -> CLOUDS_AGSL
  Sky.FOG -> FOG_AGSL
  Sky.RAIN -> RAIN_AGSL
  Sky.THUNDER -> THUNDER_AGSL
  Sky.SNOW -> SNOW_AGSL
}

/** Full-screen AGSL weather backdrop at ≤ 30 % strength, running at ≤ 30 fps only while [visible]. */
@Composable
fun SkyBackground(
  sky: Sky,
  night: Boolean,
  visible: Boolean,
  modifier: Modifier = Modifier,
) {
  val reduce = reducedMotion()
  val clearNight = sky == Sky.CLEAR && night
  val shader = remember(sky, clearNight) { RuntimeShader(shaderSource(sky, clearNight)) }
  var timeSec by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(visible, reduce) {
    if (!visible || reduce) return@LaunchedEffect
    var startNs = -1L
    var lastNs = -1L
    while (visible) {
      withFrameNanos { frameNs ->
        if (startNs < 0L) startNs = frameNs
        if (lastNs < 0L || frameNs - lastNs >= FRAME_INTERVAL_NS) {
          lastNs = frameNs
          timeSec = ((frameNs - startNs) % WRAP_NS) / 1_000_000_000f
        }
      }
    }
  }

  Canvas(modifier.fillMaxSize()) {
    shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("time", if (reduce) 0f else timeSec)
    shader.setFloatUniform("night", if (night) 1f else 0f)
    drawRect(brush = ShaderBrush(shader), alpha = SKY_ALPHA)
  }
}
