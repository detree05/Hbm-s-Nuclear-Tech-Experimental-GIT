/*
 * Light and atmosphere colour multipliers of the settings by time of day and world, and the light's colour temperature.
 * Needs /lib/settings.glsl and /lib/hbm_params.glsl first.
 */

const float LIGHT_KELVIN_T = float(LIGHT_TEMPERATURE) / 100.0; // light temperature in hundreds of kelvin
// Tanner Helland's fit of a black body's display colour; 6500 K is neutral.
const vec3 LIGHT_WARMTH_LINEAR = pow(clamp(vec3(
		LIGHT_KELVIN_T <= 66.0 ? 1.0 : 329.698727446 * pow(max(LIGHT_KELVIN_T - 60.0, 1.0), -0.1332047592) / 255.0,
		LIGHT_KELVIN_T <= 66.0 ? (99.4708025861 * log(max(LIGHT_KELVIN_T, 1.0)) - 161.1195681661) / 255.0 : 288.1221695283 * pow(max(LIGHT_KELVIN_T - 60.0, 1.0), -0.0755148492) / 255.0,
		LIGHT_KELVIN_T >= 66.0 ? 1.0 : (LIGHT_KELVIN_T <= 19.0 ? 0.0 : (138.5177312231 * log(max(LIGHT_KELVIN_T - 10.0, 1.0)) - 305.0447927307) / 255.0)
	), 0.0, 1.0), vec3(2.2)) / pow(vec3(
		1.0,
		(99.4708025861 * log(65.0) - 161.1195681661) / 255.0,
		(138.5177312231 * log(55.0) - 305.0447927307) / 255.0
	), vec3(2.2));
// The sun's and sky's light warmth, normalized to keep its brightness.
const vec3 LIGHT_WARMTH = LIGHT_WARMTH_LINEAR / dot(LIGHT_WARMTH_LINEAR, vec3(0.2126, 0.7152, 0.0722));

// x day share (sunVisibility squared), y direct-light fade at the horizon (shadowTime, 1 in orbit: no horizon), z noonFactor
vec3 dayFactors() {
	float sunY = hbmSunDirection().y;
	float visibility = clamp((sunY + 0.0625) / 0.125, 0.0, 1.0);
	float t = max(visibility - 0.5, 0.0) * 2.0;
	t *= t;
	bool orbit = (hbmFlags() & HBM_FLAG_ORBIT) != 0;
	float day = orbit ? 1.0 : visibility * visibility;
	return vec3(day, orbit ? 1.0 : t * t, sqrt(max(sunY, 0.0)));
}

// Shared time-of-day mix of a colour set: noon and morning by the horizon, night, then rain towards the mean.
vec3 timeOfDayMult(vec3 morning, vec3 noon, vec3 night, vec3 rain) {
	vec3 f = dayFactors();
	vec3 m = mix(noon, morning, (1.0 - f.z) * (1.0 - f.z));
	m = mix(night, m, f.x);
	return mix(m, dot(m, vec3(1.0 / 3.0)) * rain, rainStrength);
}

// The light's colour multiplier for this world and time of day.
vec3 lightColorMult() {
	if(hbmEnd()) return vec3(LIGHT_END_R, LIGHT_END_G, LIGHT_END_B) * LIGHT_END_I;
	int flags = hbmFlags();
	if((flags & HBM_FLAG_NO_SKY) != 0) return vec3(LIGHT_NETHER_R, LIGHT_NETHER_G, LIGHT_NETHER_B) * LIGHT_NETHER_I;
	if((flags & HBM_FLAG_ORBIT) != 0) return vec3(LIGHT_SPACE_R, LIGHT_SPACE_G, LIGHT_SPACE_B) * LIGHT_SPACE_I * LIGHT_WARMTH;
	vec3 f = dayFactors();
	vec3 morning = vec3(LIGHT_MORNING_R, LIGHT_MORNING_G, LIGHT_MORNING_B) * LIGHT_MORNING_I;
	vec3 noon = vec3(LIGHT_NOON_R, LIGHT_NOON_G, LIGHT_NOON_B) * LIGHT_NOON_I;
	vec3 night = vec3(LIGHT_NIGHT_R, LIGHT_NIGHT_G, LIGHT_NIGHT_B) * LIGHT_NIGHT_I;
	vec3 rain = vec3(LIGHT_RAIN_R, LIGHT_RAIN_G, LIGHT_RAIN_B) * LIGHT_RAIN_I;
	return timeOfDayMult(morning, noon, night, rain) * mix(vec3(1.0), LIGHT_WARMTH, f.x);
}

// The atmosphere's colour multiplier for this world and time of day.
vec3 atmColorMult() {
	if(hbmEnd()) return vec3(ATM_END_R, ATM_END_G, ATM_END_B) * ATM_END_I;
	int flags = hbmFlags();
	if((flags & HBM_FLAG_NO_SKY) != 0) return vec3(ATM_NETHER_R, ATM_NETHER_G, ATM_NETHER_B) * ATM_NETHER_I;
	vec3 morning = vec3(ATM_MORNING_R, ATM_MORNING_G, ATM_MORNING_B) * ATM_MORNING_I;
	vec3 noon = vec3(ATM_NOON_R, ATM_NOON_G, ATM_NOON_B) * ATM_NOON_I;
	vec3 night = vec3(ATM_NIGHT_R, ATM_NIGHT_G, ATM_NIGHT_B) * ATM_NIGHT_I;
	vec3 rain = vec3(ATM_RAIN_R, ATM_RAIN_G, ATM_RAIN_B) * ATM_RAIN_I;
	return timeOfDayMult(morning, noon, night, rain);
}
