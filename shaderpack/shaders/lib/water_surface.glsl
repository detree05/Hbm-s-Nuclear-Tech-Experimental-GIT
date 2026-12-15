/*
 * Water surface of gbuffers_water and dh_water: a translucent layer the GPU blends over the frame, a Fresnel
 * reflection chosen by WATER_REFLECTIONS, the star's glint and, on vanilla water, shore foam. Needs
 * /lib/settings.glsl, /lib/hbm_params.glsl, /lib/fog.glsl, /lib/light.glsl and /lib/water.glsl first.
 * /lib/shadow_sample.glsl is needed only for the SSR jitter (WATER_REFLECTIONS 2, vanilla water).
 * On DISTANT_HORIZONS in non-DH programs, declare `uniform mat4 dhProjection;` before this include (lit.fsh does).
 */

uniform sampler2D colortex4; // the opaque frame copied by deferred, read by the reflections
uniform sampler2D depthtex1; // opaque depth of the frame
uniform mat4 gbufferProjection;
uniform mat4 gbufferModelView;
uniform float viewWidth;
uniform float viewHeight;
#if defined(DH_WATER) || defined(DISTANT_HORIZONS)
uniform sampler2D dhDepthTex1; // DH's opaque depth
#endif
#ifdef DH_WATER
flat in vec2 dhDepthToView; // the projection that drew DH depth, filled by lit.vsh
#endif
#if WATER_REFLECTIONS >= 2 && !defined(DH_WATER)
uniform mat4 gbufferProjectionInverse;
#endif

const float WATER_SCATTER = 0.5; // share of the water colour the lit body shows
const float WATER_SHININESS = 400.0; // tightness of the star's glint on the surface
const float WATER_SPECULAR = 1.0; // strength of that glint
const float WATER_DENSITY = 0.06 * float(WATER_FOG) / 100.0; // extinction per block of water depth under the surface (vertical): the see-through share falls by e every ~17 blocks
const float WATER_SURFACE_OPACITY = 0.2 * float(WATER_OPACITY) / 100.0; // opacity of the water over a zero-depth bottom
const float WATER_TEXTURE_LUMA = 0.297; // dividing by it makes the luma ratio average about 1 before squaring
const float WATER_BELOW_TINT = 0.25; // opacity of the surface seen from below
const float WATER_VOID_DEPTH = 64.0; // vertical depth assumed where nothing is behind the surface
const float WATER_FOAM = 0.5 * float(WATER_FOAM_STRENGTH) / 100.0; // strength of the shore foam
const float WATER_FOAM_DEPTH = 0.6; // blocks of water under the surface where foam shows
#ifdef DH_WATER
// DH's average of vanilla's water texture; dividing it out leaves the biome tint.
const vec3 DH_WATER_TEXTURE = vec3(0.186, 0.269, 0.957);
#endif
#if WATER_REFLECTIONS >= 2 && !defined(DH_WATER)
const int SSR_STEPS = 20; // steps of the screen-space reflection march
const float WATER_SSR_DISTANCE = 48.0; // how far the reflected ray is marched, in blocks
#endif

// Squared ratio of a sample's luma to WATER_TEXTURE_LUMA: the water texture's brightness pattern, about 1 on average.
float waterTexturePattern(vec3 textureSample) {
	float pattern = luminance(textureSample) / WATER_TEXTURE_LUMA;
	return pattern * pattern;
}

#if WATER_REFLECTIONS >= 2 && !defined(DH_WATER)
// View-space position of a screen uv at a depth texture value.
vec3 waterViewPos(vec2 uv, float depth) {
	vec4 ndc = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
	vec4 view = gbufferProjectionInverse * ndc;
	return view.xyz / view.w;
}
#endif

#if WATER_REFLECTIONS >= 1
vec2 projectUv(vec4 clip) {
	return clip.xy / clip.w * 0.5 + 0.5;
}

float edgeFade(vec2 uv) {
	return smoothstep(0.0, 0.1, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));
}

// Display colour of the sky reflected at the surface: the reflected ray is projected to the screen and, where
// that pixel is still sky, the drawn sky (planets, rings) is taken. Fades to the computed sky at the screen edge.
// The result keeps the surface's sky-light factor, so a cave pool reflects no sky.
vec3 screenSkyReflection(vec3 reflected, float skyFactor) {
	vec3 skyColour = toLinear(skyReflection(reflected)) * skyFactor;
	vec4 clip = gbufferProjection * vec4(mat3(gbufferModelView) * reflected, 0.0);
	if(clip.w <= 0.0) return skyColour;
	vec2 uv = projectUv(clip);
	float edge = edgeFade(uv);
	if(edge <= 0.0) return skyColour;
	if(texture(depthtex1, uv).r < 1.0) return skyColour;
#ifdef DH_WATER
	if(texture(dhDepthTex1, uv).r < 1.0) return skyColour;
#endif
	return mix(skyColour, toLinear(texture(colortex4, uv).rgb) * skyFactor, edge);
}
#endif

#if WATER_REFLECTIONS >= 2 && !defined(DH_WATER)
// Screen-space terrain reflection: march the reflected ray in view space, projecting each step, against
// depthtex1. A hit is the ray passing behind the scene by less than the step's thickness; it is refined with
// four bisections. Returns the linear colour at the hit and how much of it to use (faded at the screen edge and
// when the ray points back toward the camera).
vec4 screenTerrainReflection(vec3 reflected, vec3 viewPos) {
	vec3 dirView = normalize(mat3(gbufferModelView) * reflected);
	float towardCamera = smoothstep(0.0, 0.2, -dirView.z);
	if(towardCamera <= 0.0) return vec4(0.0);
	float stepLength = WATER_SSR_DISTANCE / float(SSR_STEPS);
	float jitter = shadowNoise();
	vec3 previous = viewPos;
	for(int i = 1; i <= SSR_STEPS; i++) {
#if DEBUG_VIEW == 3
		debugWork += 1.0;
#endif
		vec3 point = viewPos + dirView * ((float(i) + jitter) * stepLength);
		if(point.z >= -0.05) return vec4(0.0);
		vec4 clip = gbufferProjection * vec4(point, 1.0);
		vec2 uv = projectUv(clip);
		if(edgeFade(uv) <= 0.0) return vec4(0.0);
		float sceneTexture = texture(depthtex1, uv).r;
		if(sceneTexture >= 1.0) {
			previous = point;
			continue;
		}
		float sceneDepth = -waterViewPos(uv, sceneTexture).z;
		float rayDepth = -point.z;
		float thickness = max(stepLength * 1.5, 0.5);
		if(rayDepth > sceneDepth && rayDepth - sceneDepth < thickness) {
			vec3 nearPoint = previous;
			vec3 farPoint = point;
			for(int j = 0; j < 4; j++) {
#if DEBUG_VIEW == 3
				debugWork += 1.0;
#endif
				vec3 middle = 0.5 * (nearPoint + farPoint);
				vec4 middleClip = gbufferProjection * vec4(middle, 1.0);
				vec2 middleUv = projectUv(middleClip);
				float middleScene = -waterViewPos(middleUv, texture(depthtex1, middleUv).r).z;
				if(-middle.z > middleScene) farPoint = middle; else nearPoint = middle;
			}
			vec4 hitClip = gbufferProjection * vec4(farPoint, 1.0);
			vec2 hitUv = projectUv(hitClip);
			float hitEdge = edgeFade(hitUv);
			if(hitEdge <= 0.0) return vec4(0.0);
			return vec4(toLinear(texture(colortex4, hitUv).rgb), towardCamera * hitEdge);
		}
		previous = point;
	}
	return vec4(0.0);
}
#endif

// Final display colour and alpha of a water fragment; the caller lets the GPU blend it over the frame.
vec4 shadeWater(vec3 vertexColor, vec3 textureSample, vec2 light, vec3 geometricNormal, vec3 viewPos,
		vec3 viewDir, vec3 lightDir, vec3 lightColor, vec3 ambientColor, float skyless,
		float skyFactor, float shadow) {
	// The depth behind the fragment is taken at its own screen uv.
	vec2 uv = gl_FragCoord.xy / vec2(viewWidth, viewHeight);

	// Surface colour: WATER_COLOR tinted by the biome vertex colour and, on vanilla water, the water texture's
	// brightness pattern; DH water has no texture and keeps only the biome tint.
#ifdef DH_WATER
	vec3 surfaceColor = WATER_COLOR * clamp(vertexColor / DH_WATER_TEXTURE, 0.0, 1.0);
#else
	float pattern = waterTexturePattern(textureSample);
	vec3 surfaceColor = WATER_COLOR * vertexColor * pattern;
#endif

	// Seen from below: the surface colour blended over the frame; the underwater fog applied after this does
	// the rest.
	if(isEyeInWater == 1) {
		return vec4(clamp(toDisplay(surfaceColor), 0.0, 1.0), WATER_BELOW_TINT);
	}

	// Vertical depth of the bottom under the surface; nothing behind means deep water. Side faces (waterfalls, pool
	// walls) are seen sideways, so they keep the water along the view ray.
	float depthBelow = WATER_VOID_DEPTH;
	float toVertical = abs(geometricNormal.y) > 0.5 ? max(viewDir.y, 0.0) : 1.0;
	float bottom = 0.0;
	bool hasBottom;
#ifdef DH_WATER
	float sceneDepthTexture = texture(dhDepthTex1, uv).r;
	hasBottom = sceneDepthTexture < 1.0;
	if(hasBottom) bottom = dhDepthToView.y / (sceneDepthTexture * 2.0 - 1.0 + dhDepthToView.x);
#else
	float sceneDepthTexture = texture(depthtex1, uv).r;
	hasBottom = sceneDepthTexture < 1.0;
	bool vanillaBottom = hasBottom;
	if(hasBottom) bottom = viewDistance(gbufferProjection, sceneDepthTexture);
#ifdef DISTANT_HORIZONS
	// No vanilla bottom drawn under this water: DH's ground is the bottom.
	if(!hasBottom) {
		float dhSceneDepth = texture(dhDepthTex1, uv).r;
		if(dhSceneDepth < 1.0) {
			bottom = viewDistance(dhProjection, dhSceneDepth);
			hasBottom = true;
		}
	}
#endif
#endif
	if(hasBottom) {
		float thickness = max(length(viewPos) * (bottom / -viewPos.z - 1.0), 0.0);
		depthBelow = thickness * toVertical;
	}

	// The water body itself, lit as a surface.
	float sunUp = max(lightDir.y, 0.0);
	vec3 bodyLight = shadeLight(light, ambientColor, lightColor, skyless, vec3(0.0, 1.0, 0.0), sunUp * shadow, sunUp, length(viewPos), vec4(0.0));
	vec3 deep = toLinear(toneMap(toLinear(surfaceColor) * WATER_SCATTER * bodyLight));

	// The surface keeps its geometric normal turned toward the viewer: the plane stays flat and both copies of
	// vanilla's top quad take the same path.
	vec3 normal = geometricNormal;
	if(dot(normal, viewDir) < 0.0) normal = -normal;

	vec3 reflected = reflect(-viewDir, normal);
#if WATER_REFLECTIONS >= 1
	bool reflectionsOff = hbmProfileOff(HBM_PROFILE_WATER_REFLECTIONS);
	vec3 reflection = reflectionsOff
		? toLinear(skyReflection(reflected)) * skyFactor
		: screenSkyReflection(reflected, skyFactor);
#else
	vec3 reflection = toLinear(skyReflection(reflected)) * skyFactor;
#endif
#if WATER_REFLECTIONS >= 2 && !defined(DH_WATER)
	if(!reflectionsOff) {
		vec4 terrain = screenTerrainReflection(reflected, viewPos);
		reflection = mix(reflection, terrain.rgb, terrain.a);
	}
#endif
	float F = fresnel(max(dot(normal, viewDir), 0.0), 0.02);
	vec3 glint = lightColor * (pow(max(dot(reflected, lightDir), 0.0), WATER_SHININESS) * (WATER_SPECULAR * shadow));

	// Opacity of the water layer: the surface itself plus the body behind it, by the vertical depth so distant
	// water stays as clear as near water.
	float bodyAlpha = WATER_SURFACE_OPACITY + (1.0 - WATER_SURFACE_OPACITY) * (1.0 - exp(-WATER_DENSITY * depthBelow));

	// Shore foam on the up-facing top surface over a vanilla bottom, broken up by the water texture.
#ifndef DH_WATER
	if(geometricNormal.y > 0.9 && vanillaBottom) {
		float ripple = clamp(pattern, 0.5, 1.0);
		float ramp = clamp(1.0 - depthBelow / WATER_FOAM_DEPTH, 0.0, 1.0);
		float foam = WATER_FOAM * ramp * ramp * ripple;
		vec3 litFoam = toLinear(toneMap(toLinear(vec3(0.9, 0.95, 1.0)) * bodyLight));
		deep = mix(deep, litFoam, foam);
		bodyAlpha = mix(bodyAlpha, 1.0, foam);
	}
#endif

	// Straight alpha that the GPU blends over the frame.
	vec3 premultiplied = deep * bodyAlpha * (1.0 - F) + reflection * F + glint;
	float alpha = clamp(bodyAlpha * (1.0 - F) + F + max(max(glint.r, glint.g), glint.b), 0.0, 1.0);
	vec3 rgb = premultiplied / max(alpha, 1e-3);
	return vec4(clamp(toDisplay(rgb), 0.0, 1.0), alpha);
}
