#version 130

/*
const int colortex0Format = RGBA16; // the frame, tone-mapped HDR; 16 bits so decoding the bright end does not band; A = bloom weight from composite (BLOOM_STRENGTH, in the Nether growing with distance)
const int colortex2Format = RGBA16; // dh_terrain's LOD colour without direct celestial light, encoded like colortex0; A 1 on LOD terrain
const int colortex4Format = RGBA16; // deferred's copy of the opaque frame for water reflections
const int colortex5Format = RGBA16F; // linear HDR for bloom and metering
const int colortex6Format = RGBA16F; // bloom tiles and the exposure texel
const bool colortex6Clear = false; // the exposure carries over to the next frame
const int colortex7Format = RG16F; // deferred's soft clouds: R alpha, G mean distance in blocks, read by translucent programs
 */

#include "/lib/settings.glsl"
#include "/lib/hbm_params.glsl"
#include "/lib/fog.glsl"
#include "/lib/light.glsl"
#include "/lib/post.glsl"

uniform sampler2D colortex0;
uniform sampler2D colortex6;

in vec2 texcoord;

#ifdef DEBUG_PARAMS
vec3 hbmDebugOverlay(vec3 color) {
	vec2 outerMax = vec2(viewWidth - 8.0, viewHeight - 8.0);
	vec2 outerMin = outerMax - vec2(336.0, 28.0);

	if(gl_FragCoord.x < outerMin.x || gl_FragCoord.x >= outerMax.x || gl_FragCoord.y < outerMin.y || gl_FragCoord.y >= outerMax.y) return color;

	int state = hbmParamsState();
	vec3 frameColor;
	if(state == HBM_PARAMS_OK) frameColor = vec3(0.2, 0.9, 0.2);
	else if(state == HBM_PARAMS_OTHER_VERSION) frameColor = vec3(1.0, 0.85, 0.1);
	else frameColor = vec3(0.9, 0.15, 0.15);

	vec2 innerMin = outerMin + vec2(2.0);
	vec2 innerMax = outerMax - vec2(2.0);

	if(gl_FragCoord.x < innerMin.x || gl_FragCoord.x >= innerMax.x || gl_FragCoord.y < innerMin.y || gl_FragCoord.y >= innerMax.y) return frameColor;

	float relX = gl_FragCoord.x - innerMin.x;
	float relY = gl_FragCoord.y - innerMin.y;

	int column = int(floor(relX / 28.0));
	float within = relX - float(column) * 28.0;

	if(within >= 24.0) return vec3(0.0);

	if(column == 6) {
		if(relY < 8.0) {
			int bit = int(floor(within / 4.0));
			return (hbmFlags() & (1 << bit)) != 0 ? vec3(1.0) : vec3(0.15);
		}
		float pressure = sqrt(clamp(hbmPressure() / 16.0, 0.0, 1.0));
		return vec3(pressure);
	}

	if(column == 11) {
		float exposure = texelFetch(colortex6, exposureTexel(), 0).r;
		// The column is 0 at the bottom and EXPOSURE_MAX at the top; the green line marks exposure 1.
		if(abs(relY - (innerMax.y - innerMin.y) / EXPOSURE_MAX) < 1.0) return vec3(0.0, 1.0, 0.0);
		return vec3(clamp(exposure / EXPOSURE_MAX, 0.0, 1.0));
	}

	vec4 texel = hbmTexel(column);
	if(relY < 8.0) return vec3(texel.a);
	return texel.rgb;
}
#endif

// Cubic B-spline weights for four taps.
vec4 cubic(float v) {
	vec4 n = vec4(1.0, 2.0, 3.0, 4.0) - v;
	vec4 s = n * n * n;
	float x = s.x;
	float y = s.y - 4.0 * s.x;
	float z = s.z - 4.0 * s.y + 6.0 * s.x;
	float w = 6.0 - x - y - z;
	return vec4(x, y, z, w) * (1.0 / 6.0);
}

// Samples bloom tile lod with a cubic B-spline built from four bilinear taps.
vec3 bloomTile(int lod) {
	vec2 origin = bloomTileOrigin(lod);
	float size = exp2(-float(lod));
	vec2 texel = 1.0 / vec2(viewWidth, viewHeight);
	vec2 uv = clamp(origin + texcoord * size, origin + texel * 0.5, origin + size - texel * 0.5);

	vec2 pos = (uv - origin) / texel - 0.5;
	vec2 fxy = fract(pos);
	pos -= fxy;

	vec4 xcubic = cubic(fxy.x);
	vec4 ycubic = cubic(fxy.y);

	vec4 c = pos.xxyy + vec2(-0.5, 1.5).xyxy;
	vec4 s = vec4(xcubic.xz + xcubic.yw, ycubic.xz + ycubic.yw);
	vec4 offset = c + vec4(xcubic.yw, ycubic.yw) / s;

	vec2 tileSize = size * vec2(viewWidth, viewHeight);
	offset = clamp(offset, vec4(0.5), tileSize.xxyy - 0.5); // offset is x0, x1, y0, y1
	offset = vec4(origin.x + offset.x * texel.x, origin.x + offset.y * texel.x, origin.y + offset.z * texel.y, origin.y + offset.w * texel.y);

	vec3 sample0 = texture(colortex6, offset.xz).rgb;
	vec3 sample1 = texture(colortex6, offset.yz).rgb;
	vec3 sample2 = texture(colortex6, offset.xw).rgb;
	vec3 sample3 = texture(colortex6, offset.yw).rgb;
	float sx = s.x / (s.x + s.y);
	float sy = s.z / (s.z + s.w);
	return mix(mix(sample3, sample2, sx), mix(sample1, sample0, sx), sy);
}

void main() {
	vec4 frame = texture(colortex0, texcoord);

	vec3 hdr = decodeHdr(frame.rgb);
	if(BLOOM_STRENGTH > 0.0) {
		vec3 bloom = vec3(0.0);
		for(int lod = BLOOM_FIRST_LOD; lod <= BLOOM_LAST_LOD; lod++) bloom += bloomTile(lod);
		bloom /= float(BLOOM_LAST_LOD - BLOOM_FIRST_LOD + 1);
		hdr = mix(hdr, bloom, frame.a);
	}
#ifdef AUTO_EXPOSURE
	hdr *= texelFetch(colortex6, exposureTexel(), 0).r;
#endif
	vec3 color = encodeHdr(hdr);

#ifdef DEBUG_PARAMS
	color = hbmDebugOverlay(color);
#endif

	gl_FragData[0] = vec4(color, 1.0);
}
