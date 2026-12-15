/*
 * Shared lit fragment program. Defines:
 *   ENTITY        hurt flash colour
 *   TERRAIN       gives block ids (blockId), the liquid and glass sheen and BountifulStars' foliage on 10001-10003
 *   NO_SHADOW_MAP shadow guessed from sky light: DH LODs, the mod's clouds, and every program while SHADOWS is off
 *   DH            Distant Horizons LODs: no texture, hidden where vanilla chunks draw, fade into fog at the LOD edge
 *   DH_WATER      dh_water: LOD water gets the water surface look, other LODs keep the normal path, set together with DH
 *   DH_GENERIC    DH clouds, beacon beams and the mod's far machines: only hidden behind vanilla geometry, not cut at the vanilla range; only clouds get the cloud look, dropped while SOFT_CLOUDS has a cloud map
 *   DH_TERRAIN    dh_terrain, opaque LODs: glow by DH material, block noise, writes its colour without direct light to colortex2 for deferred's screen shadows; set together with DH
 *   CLOUDS        the mod's own clouds: shaded by direction, implies NO_SHADOW_MAP, dropped while SOFT_CLOUDS has a cloud map
 *   WATER         gbuffers_water: water blocks get the surface look, other translucent blocks keep the normal path
 * While DH is loaded (DISTANT_HORIZONS) the vanilla variants give way to nearer DH geometry.
 */

#ifdef DH
#define NO_SHADOW_MAP
#endif
#ifdef CLOUDS
#define NO_SHADOW_MAP
#endif

#if defined(DISTANT_HORIZONS) && !defined(DH)
uniform sampler2D dhDepthTex0;
uniform mat4 dhProjection;
#endif

#include "/lib/settings.glsl"
// The target list sits after the settings include: DEBUG_VIEW and the program's defines only exist from here on.
#if DEBUG_VIEW == 4 || DEBUG_VIEW == 6 || (DEBUG_VIEW == 3 && (defined(WATER) || defined(DH_WATER)))
#define DEBUG_WRITES
#endif
#if defined(DEBUG_WRITES) && (defined(DH_TERRAIN) || defined(DH_GENERIC))
/* RENDERTARGETS: 0,2,3 */
#define DEBUG_TARGET 2
#elif defined(DEBUG_WRITES)
/* RENDERTARGETS: 0,3 */
#define DEBUG_TARGET 1
#elif defined(DH_TERRAIN) || defined(DH_GENERIC)
/* RENDERTARGETS: 0,2 */
#else
/* RENDERTARGETS: 0 */
#endif
#ifndef SHADOWS
#define NO_SHADOW_MAP
#endif
#include "/lib/hbm_params.glsl"
#include "/lib/color_mults.glsl"
#include "/lib/fog.glsl"
#include "/lib/light.glsl"
#include "/lib/lamp_light.glsl"
#include "/lib/atmosphere.glsl"
#include "/lib/clouds.glsl"
#ifdef TERRAIN
#include "/lib/block_ids.glsl"
#endif
#include "/lib/water.glsl"
#ifndef NO_SHADOW_MAP
#include "/lib/shadow.glsl"
#endif
#include "/lib/shadow_sample.glsl"
#if defined(WATER) || defined(DH_WATER)
#include "/lib/water_surface.glsl"
#endif

#if defined(DH_TERRAIN) && defined(SCREEN_SHADOWS)
// dh_terrain writes its colour without direct light to colortex2 for deferred's screen shadows.
#define NO_SUN_OUT
#endif

#ifdef DH
uniform sampler2D depthtex0;
uniform sampler2D hbmChunks;
#else
uniform sampler2D gtexture;
#endif

#if defined(SOFT_CLOUDS) && (defined(WATER) || defined(DH_WATER))
uniform sampler2D colortex7; // deferred's soft clouds: R alpha, G mean distance in blocks
#endif

#ifdef DH_TERRAIN
const float LOD_NOISE = 0.07; // brightness spread of 1-block cells: LODs carry one flat colour per block
const float LOD_NOISE_COARSE = 0.05; // brightness spread of 4x4-block cells, still visible where 1-block cells are smaller than a pixel
uniform mat4 gbufferProjection;
uniform float viewHeight;

float cellHash(ivec3 cell) {
	uint x = uint(cell.x) * 73856093u ^ uint(cell.y) * 19349663u ^ uint(cell.z) * 83492791u;
	x ^= x >> 13u;
	x *= 0x5bd1e995u;
	x ^= x >> 15u;
	return float(x) * (1.0 / 4294967296.0);
}

// An octave fades out once its cell is a few pixels small, otherwise far fields shimmer; the noise is fixed to the world and does not flicker.
float lodNoise(vec3 worldPos, vec3 normal, float distance) {
	vec3 block = floor(worldPos - normal * 0.5); // the block the face belongs to
	ivec3 fine = ivec3(block);
	ivec3 coarse = ivec3(floor(block / 4.0)) + ivec3(7919, 104729, 1299709); // offset so the two octaves differ
	float pixels = gbufferProjection[1][1] * viewHeight * 0.5 / distance; // screen pixels per block
	return (cellHash(fine) * 2.0 - 1.0) * LOD_NOISE * smoothstep(1.5, 4.0, pixels)
		+ (cellHash(coarse) * 2.0 - 1.0) * LOD_NOISE_COARSE * smoothstep(1.5, 4.0, 4.0 * pixels);
}
#endif

#ifdef ENTITY
uniform vec4 entityColor;
#endif

#if defined(HANDHELD_LIGHT) && !defined(DH)
uniform int heldBlockLightValue;
uniform int heldBlockLightValue2;
#endif

in vec4 vertexColor;
in vec2 texcoord;
in vec2 lmcoord;
in vec3 viewPos;
in vec3 worldNormal;
in vec3 playerPos;

#ifdef TERRAIN
flat in float blockId;
in float bladeSide;
#endif

flat in float glows;

#ifndef NO_SHADOW_MAP
in vec3 shadowPos;
flat in float shadowRadius;
#endif

flat in vec3 lightDir;
flat in vec3 lightColor;
flat in vec3 ambientColor;
flat in float skyless;
flat in float diffuseOverride;
flat in float hazeDensityV;
flat in vec3 hazeGlowV;

#ifdef DH_GENERIC
flat in float dhCloud;
#endif

#ifdef DH_WATER
flat in float dhWater;
#endif

#ifdef DH
// The mod marks the chunks vanilla draws; without the mask, assume every chunk inside far is drawn.
bool vanillaDrawsChunk(vec3 worldPos) {
	vec2 chunk = floor(worldPos.xz / 16.0);
	vec4 texel = texelFetch(hbmChunks, ivec2(mod(chunk, 128.0)), 0);
	if(texel.g < 0.5) return true;
	return texel.r > 0.5;
}

// Celeritas also skips sections whose nearest point is `far` or more above or below the camera, so from high up the ground keeps its LODs.
bool vanillaDrawsSection(float blockY) {
	float sectionMin = floor(blockY / 16.0) * 16.0;
	float dy = max(max(sectionMin - cameraPosition.y, cameraPosition.y - (sectionMin + 16.0)), 0.0);
	return dy < far;
}
#endif

void main() {
	// First: pixelatedShadowPos needs derivatives, undefined after a discard or in branches.
#ifndef NO_SHADOW_MAP
#ifdef PIXELATED_SHADOWS
	vec3 litShadowPos = pixelatedShadowPos(shadowPos, texcoord, vec2(textureSize(gtexture, 0)));
#else
	vec3 litShadowPos = shadowPos;
#endif
#endif
	// No block clouds or DH clouds in worlds without a sky, with or without SOFT_CLOUDS.
#ifdef CLOUDS
	if((hbmFlags() & HBM_FLAG_NO_SKY) != 0) discard;
#elif defined(DH_GENERIC)
	if(dhCloud > 0.5 && (hbmFlags() & HBM_FLAG_NO_SKY) != 0) discard;
#endif
#ifdef SOFT_CLOUDS
	// Deferred draws the clouds as soft volumes from the same map; without the mod's map the block clouds stay.
#ifdef CLOUDS
	if(cloudMapActive()) discard;
#elif defined(DH_GENERIC)
	if(dhCloud > 0.5 && cloudMapActive()) discard;
#endif
#endif
#if defined(DISTANT_HORIZONS) && !defined(DH)
	// DH draws its LODs and clouds first into its own depth, vanilla geometry behind them must not cover them; the hand is safe because DH never draws nearer than 1 block.
	float dhDepth = texelFetch(dhDepthTex0, ivec2(gl_FragCoord.xy), 0).r;
	if(dhDepth < 1.0) {
		float dhViewDist = viewDistance(dhProjection, dhDepth);
		if(dhViewDist < -viewPos.z - max(1.0, 0.01 * -viewPos.z)) discard;
	}
#ifdef WATER
	// Celeritas may leave the bottom sections under far water undrawn: where DH drew water here, vanilla water gives way to it.
	vec2 screenUv = gl_FragCoord.xy / vec2(viewWidth, viewHeight);
	if(texture(depthtex1, screenUv).r >= 1.0 && dhDepth < texture(dhDepthTex1, screenUv).r) discard;
#endif
#endif
#ifdef DH
	// LOD fragments give way wherever vanilla chunks draw.
	float horizontal = length(playerPos.xz);
#ifndef DH_GENERIC
	// DH clouds and beacon beams replace vanilla ones near the player too, and the mod's far machines switch themselves off where the real machine draws,
	// so only terrain LODs are hidden inside far over sections vanilla draws (horizontal and vertical range, loaded chunks).
	if(horizontal < far && vanillaDrawsSection(cameraPosition.y + playerPos.y - normalize(worldNormal).y * 0.5) && vanillaDrawsChunk(cameraPosition + playerPos)) discard;
#endif
	// Any vanilla depth here means a vanilla chunk owns the pixel (chunks reach past far in chunk steps; DH draws water before vanilla water).
	if(texelFetch(depthtex0, ivec2(gl_FragCoord.xy), 0).r < 1.0) discard;

	vec4 albedo = vertexColor;
#ifdef DH_TERRAIN
	albedo.rgb *= 1.0 + lodNoise(cameraPosition + playerPos, normalize(worldNormal), length(viewPos)) * (LOD_NOISE_STRENGTH / 100.0);
#endif
#else
	vec4 rawSample = texture(gtexture, texcoord);
	vec4 albedo = rawSample * vertexColor;
#endif

#ifdef ENTITY
	albedo.rgb = mix(albedo.rgb, entityColor.rgb, entityColor.a);
#endif

#ifdef TERRAIN
	// One side of every blade is darker, so crossed plants read as volumes.
	bool foliage = blockId > BLOCK_PLANT - 0.5 && blockId < BLOCK_PLANT_RIGID + 0.5;
	bool wavingFoliage = isBlock(blockId, BLOCK_PLANT) || isBlock(blockId, BLOCK_PLANT_UPPER);
	if(wavingFoliage) albedo.rgb *= 0.97 - 0.2 * bladeSide;
#endif

	vec2 light = clamp((lmcoord - 1.0 / 32.0) * 16.0 / 15.0, 0.0, 1.0);

	float fullbright = emissive(light.x);
#ifdef TERRAIN
	float ownLight = light.x;
#endif

	float worldBlockLevel = light.x * 15.0;
	float heldLevel = 0.0;
#if defined(HANDHELD_LIGHT) && !defined(DH)
	// Vanilla-like falloff of one level per block from the camera, taken after the fullbright test so nothing near a torch turns into a 240 glow.
	heldLevel = clamp(float(max(heldBlockLightValue, heldBlockLightValue2)) - length(playerPos), 0.0, 15.0);
	light.x = max(light.x, heldLevel / 15.0);
#endif

	vec3 normal = normalize(worldNormal);

	bool cloud = false;
#ifdef DH_GENERIC
	cloud = dhCloud > 0.5;
#endif
#ifdef CLOUDS
	cloud = true;
#endif

	vec3 color;
#ifdef NO_SUN_OUT
	// Deferred mixes towards colorNoSun by the screen shadow; haze and fog are already in both, so far shadows fade by themselves.
	vec3 colorNoSun;
#endif
	if(cloud) {
#ifdef DH_GENERIC
		color = cloudShade(albedo.rgb, normal, lightDir, lightColor, 1.0);
#else
		color = cloudShade(albedo.rgb, normal, lightDir, lightColor, 0.0);
#endif
	} else {
		float diffuse = diffuseOverride >= 0.0 ? diffuseOverride : max(dot(normal, lightDir), 0.0);
		// BountifulStars' side shading, faces turned to the light keep at least 0.4 of it; the shadow map is not read for faces turned away, so the step at 0 is smoothed.
		// In orbit the sun lights from any side, so plain cosine.
		bool orbit = (hbmFlags() & HBM_FLAG_ORBIT) != 0;
		float lightShare = diffuseOverride >= 0.0 ? diffuseOverride : (orbit ? diffuse : (diffuse + 0.4) * 0.714 * smoothstep(0.0, 0.1, diffuse));

		vec3 directLight = lightColor;
		float shadow = 0.0;
		float foliageBoost = 1.0;
#ifdef TERRAIN
		float againstLight = 0.0;
		// Near waving plants take more direct light around noon.
		if(wavingFoliage) foliageBoost = 1.0 + 0.004 * dayFactors().z * max(80.0 - length(viewPos), 0.0);
#endif
		if(diffuse > 0.0 && max(max(lightColor.r, lightColor.g), lightColor.b) > 0.0) {
			// Skyless worlds have no sky light, the End's light still reaches everything open to it.
			float skyLight = mix(light.y, 1.0, skyless);
			// Without the map open sky means sunlight, like BountifulStars sky light to the 8th.
			float skyGuess = pow(skyLight, 8.0);

#ifdef NO_SHADOW_MAP
			shadow = skyGuess;
#else
			float fade = shadowFade(litShadowPos);
#ifdef TERRAIN
			// Past the map, foliage keeps the shade its blades would cast on each other.
			if(foliage) {
				float noon = dayFactors().z;
				skyGuess *= mix(0.6 + 0.3 * noon * noon, 1.0, (1.0 - fade) * (1.0 - fade));
			}
#endif
			bool shadowMapOn = !hbmProfileOff(HBM_PROFILE_SHADOW_MAP);
			float mapped = fade < 1.0 && shadowMapOn ? sampleShadow(litShadowPos, shadowRadius, diffuseOverride >= 0.0 ? 1.0 : diffuse) : 1.0;
			shadow = mix(mapped, skyGuess, fade);
#ifdef TERRAIN
			// Light shines through the blades when looking towards it.
			if(foliage && isEyeInWater == 0) againstLight = pow(max(dot(normalize(playerPos), lightDir), 0.0), 10.0) * 0.8 * (1.0 - fade);
#endif

			// Light that comes through water loses colour along the way and is focused into caustics.
			if(fade < 1.0 && shadowMapOn) {
				float waterPath = waterAlongLight(litShadowPos);
				if(waterPath > 0.0) {
					vec3 underWater = lightColor * exp(-waterExtinction(waterColorAtCamera()) * waterPath);
					underWater *= caustics(cameraPosition + playerPos, lightDir, waterPath);
					directLight = mix(lightColor, underWater, 1.0 - fade);
				}
			}
#endif

			// No sunlight deep underground, even through gaps in the map.
			shadow *= smoothstep(0.0, 0.2, skyLight);
			shadow *= cloudShadow(cameraPosition + playerPos, lightDir);
		}

		vec3 viewDir = normalize(-playerPos);
		float skyFactor = mix(light.y * light.y, 1.0, skyless);

#if defined(WATER) || defined(DH_WATER)
#ifdef DH_WATER
		bool isWater = dhWater > 0.5;
#else
		bool isWater = isBlock(blockId, BLOCK_WATER);
#endif
		if(isWater) {
#ifdef DH_WATER
			// DH has no texture, shadeWater ignores it there.
			vec3 waterTexture = vertexColor.rgb;
#else
			vec3 waterTexture = rawSample.rgb;
#endif
			vec4 result = shadeWater(vertexColor.rgb, waterTexture, light, normal, viewPos, viewDir, lightDir, directLight, ambientColor, skyless, skyFactor, shadow);
			color = result.rgb;
			albedo.a = result.a;
		} else
#endif
		{
			float wet = 0.0;
#ifndef DH_GENERIC
			if(diffuseOverride < 0.0) wet = wetAmount(light, normal);
#endif

			vec3 shadeNormal = diffuseOverride >= 0.0 ? vec3(0.0, 1.0, 0.0) : normal;
			vec3 linearAlbedo = toLinear(albedo.rgb);
			vec4 lamp = vec4(0.0);
#ifndef DH
			lamp = lampLight(cameraPosition + playerPos, normal, worldBlockLevel, heldLevel);
#endif
			vec3 lit = linearAlbedo * shadeLight(light, ambientColor, directLight, skyless, shadeNormal, lightShare * shadow * foliageBoost, lightShare, length(viewPos), lamp);
#ifdef TERRAIN
			// BountifulStars' subsurface highlight, added in its display-like units, not tinted by the albedo.
			if(againstLight > 0.0) {
				vec3 hue = pow(toDisplay(lightColor), vec3(0.37));
				hue /= max(length(hue), 1e-4);
				vec3 f = dayFactors();
				lit = toLinear(toDisplay(lit) + hue * (0.3 + 1.5 * f.x) * (1.0 - 0.85 * rainStrength) * againstLight * shadow * foliageBoost * f.y);
			}
#endif
			lit += wetSheen(normal, viewDir, lightDir, lightColor, skyFactor, shadow, wet);
#ifdef TERRAIN
			if(isBlock(blockId, BLOCK_LIQUID)) {
				vec3 wave = waterWaveNormal((cameraPosition + playerPos).xz, 0.5 * waterWaveStrength(light.y));
				vec3 liquidNormal = normal.y > 0.1 ? normalize(normal + (wave - vec3(0.0, 1.0, 0.0))) : normal;
				lit += sheen(liquidNormal, viewDir, lightDir, lightColor, skyFactor, shadow, SHEEN_F0);
			}
			if(isBlock(blockId, BLOCK_GLASS)) {
				lit += sheen(normal, viewDir, lightDir, lightColor, skyFactor, shadow, SHEEN_F0);
#ifdef WATER
				// Translucent glass reflects more at a grazing angle.
				albedo.a = albedo.a + (1.0 - albedo.a) * fresnel(max(dot(normal, viewDir), 0.0), SHEEN_F0);
#endif
			}
#endif
			vec3 glow = glowEmission(albedo.rgb) * glows;
#ifdef TERRAIN
			lit += glow * ownLight;
#else
			lit += glow;
#endif
			color = mix(toneMap(lit), albedo.rgb, fullbright);
#ifdef NO_SUN_OUT
			vec3 litNoSun = linearAlbedo * shadeLight(light, ambientColor, directLight, skyless, shadeNormal, 0.0, lightShare, length(viewPos), lamp);
			litNoSun += wetSheen(normal, viewDir, lightDir, lightColor, skyFactor, 0.0, wet);
			litNoSun += glow;
			colorNoSun = mix(toneMap(litNoSun), albedo.rgb, fullbright);
#endif
		}
	}

	color = applyHaze(color, playerPos, hazeDensityV, hazeGlowV, lightDir);
#ifdef NO_SUN_OUT
	colorNoSun = applyHaze(colorNoSun, playerPos, hazeDensityV, hazeGlowV, lightDir);
#endif
#ifdef DH_GENERIC
	// DH clouds: horizontal distance plus 32 blocks, so overhead clouds stay faintly visible in thick air; other DH boxes fog like the LODs.
	float fogDist = cloud ? horizontal + 32.0 : length(viewPos);
#else
	float fogDist = length(viewPos);
#endif
	color = applyFog(color, fogDist); // GL fog, same as vanilla chunks (no-op while fog is off)
#ifdef NO_SUN_OUT
	colorNoSun = applyFog(colorNoSun, fogDist);
#endif
#ifdef DH
	// Where DH switched vanilla fog off, LODs still fade into fog at the LOD edge.
	float d = clamp((horizontal - far) / max(float(dhRenderDistance) - far, 1.0), 0.0, 1.0);
	color = mix(color, dimensionFogColor(), 1.0 - exp(-LOD_EDGE_FOG * d * d));
#ifdef NO_SUN_OUT
	colorNoSun = mix(colorNoSun, dimensionFogColor(), 1.0 - exp(-LOD_EDGE_FOG * d * d));
#endif
#endif
#if defined(SOFT_CLOUDS) && (defined(WATER) || defined(DH_WATER))
	// Water and other translucent blocks draw after deferred's clouds and blend over them; one behind a cloud must not cover it.
	vec2 cloudFront = texelFetch(colortex7, ivec2(gl_FragCoord.xy), 0).rg;
	if(length(viewPos) > cloudFront.g) albedo.a *= 1.0 - cloudFront.r;
#endif
	gl_FragData[0] = vec4(color, albedo.a);
#ifdef NO_SUN_OUT
	gl_FragData[1] = vec4(colorNoSun, 1.0);
#elif defined(DH_GENERIC) && defined(SCREEN_SHADOWS)
	// A DH box (cloud, beacon beam, far machine) drawn over a LOD removes its mark.
	gl_FragData[1] = vec4(0.0);
#endif
#if DEBUG_VIEW == 3 && (defined(WATER) || defined(DH_WATER))
#if WATER_REFLECTIONS >= 2 && !defined(DH_WATER)
	gl_FragData[DEBUG_TARGET] = vec4(debugWork / float(SSR_STEPS + 4), 0.0, 0.0, 1.0);
#else
	gl_FragData[DEBUG_TARGET] = vec4(0.0, 0.0, 0.0, 1.0);
#endif
#elif DEBUG_VIEW == 4
	gl_FragData[DEBUG_TARGET] = vec4(debugWork / float(SHADOW_SAMPLES), 0.0, 0.0, 1.0);
#elif DEBUG_VIEW == 6
	gl_FragData[DEBUG_TARGET] = vec4(1.0 / 8.0, 0.0, 0.0, 1.0);
#endif
}
