#version 130

/* RENDERTARGETS: 6 */

const bool colortex5MipmapEnabled = true;

// Builds the bloom tiles and the auto exposure texel in colortex6; final reads them next pass.

#include "/lib/settings.glsl"
#include "/lib/hbm_params.glsl"
#include "/lib/post.glsl"

uniform sampler2D colortex5;
uniform sampler2D colortex6;
uniform float frameTime;

const float EXPOSURE_KEY = 0.35; // average scene luminance that gets exposure 1; tune so a clear noon on Kerbin shows about 1
const float EXPOSURE_ADAPT = 0.7; // share of a brightness change that adaptation makes up
const float EXPOSURE_BRIGHTEN = 0.7; // adaptation speed per second toward a brighter image, getting used to the dark
const float EXPOSURE_DARKEN = 2.5; // adaptation speed per second toward a darker image, getting used to light

in vec2 texcoord;

void main() {
	if(ivec2(gl_FragCoord.xy) == exposureTexel()) {
		float avgLog = 0.0;
		float weights = 0.0;
		for(int y = 0; y < 5; y++) {
			for(int x = 0; x < 5; x++) {
				vec2 uv = vec2(0.1 + 0.2 * float(x), 0.1 + 0.2 * float(y));
				float weight = exp(-4.0 * dot(uv - 0.5, uv - 0.5));
				avgLog += textureLod(colortex5, uv, float(BLOOM_LAST_LOD)).a * weight;
				weights += weight;
			}
		}
		avgLog /= weights;

		float target = clamp(pow(EXPOSURE_KEY / exp2(avgLog), EXPOSURE_ADAPT), EXPOSURE_MIN, EXPOSURE_MAX);
		float prev = texelFetch(colortex6, exposureTexel(), 0).r;
		if(!(prev >= EXPOSURE_MIN && prev <= EXPOSURE_MAX)) prev = target;

		float speed = target > prev ? EXPOSURE_BRIGHTEN : EXPOSURE_DARKEN;
		float exposure = exp2(mix(log2(prev), log2(target), 1.0 - exp(-frameTime * speed)));
		gl_FragData[0] = vec4(exposure, 0.0, 0.0, 1.0);
		return;
	}

	bool bloomOff = hbmProfileOff(HBM_PROFILE_BLOOM);
	for(int lod = BLOOM_FIRST_LOD; lod <= BLOOM_LAST_LOD; lod++) {
		vec2 origin = bloomTileOrigin(lod);
		float size = exp2(-float(lod));
		if(texcoord.x >= origin.x && texcoord.x < origin.x + size && texcoord.y >= origin.y && texcoord.y < origin.y + size) {
			// Without bloom the tiles are still cleared to zero, just not sampled.
			if(bloomOff) {
				gl_FragData[0] = vec4(0.0, 0.0, 0.0, 1.0);
				return;
			}
			vec2 rel = (texcoord - origin) / size;
			vec2 texel = exp2(float(lod)) / vec2(viewWidth, viewHeight);
			vec3 color = vec3(0.0);
			for(int y = 0; y < 5; y++) {
				for(int x = 0; x < 5; x++) {
					vec2 uv = rel + vec2(float(x - 2), float(y - 2)) * texel;
					uv = clamp(uv, texel * 0.5, vec2(1.0) - texel * 0.5);
					float wx = x == 0 || x == 4 ? 1.0 : (x == 1 || x == 3 ? 4.0 : 6.0);
					float wy = y == 0 || y == 4 ? 1.0 : (y == 1 || y == 3 ? 4.0 : 6.0);
					color += textureLod(colortex5, uv, float(lod)).rgb * (wx * wy);
				}
			}
			gl_FragData[0] = vec4(color / 256.0, 1.0);
			return;
		}
	}

	discard;
}
