package com.hbm.items.special;

import com.hbm.items.special.ItemBedrockOreNew.BedrockOreOutput;

public class CelestialBedrockOreType {

	public String bodyId;
	public final int index;
	public final int light;
	public final int dark;
	public final String suffix;
	public final BedrockOreOutput primary1, primary2;
	public final BedrockOreOutput byproductAcid1, byproductAcid2, byproductAcid3;
	public final BedrockOreOutput byproductSolvent1, byproductSolvent2, byproductSolvent3;
	public final BedrockOreOutput byproductRad1, byproductRad2, byproductRad3;

	public CelestialBedrockOreType(int index, int light, int dark, String suffix,
			BedrockOreOutput p1, BedrockOreOutput p2,
			BedrockOreOutput bA1, BedrockOreOutput bA2, BedrockOreOutput bA3,
			BedrockOreOutput bS1, BedrockOreOutput bS2, BedrockOreOutput bS3,
			BedrockOreOutput bR1, BedrockOreOutput bR2, BedrockOreOutput bR3) {
		this.index = index;
		this.light = light;
		this.dark = dark;
		this.suffix = suffix;
		this.primary1 = p1; this.primary2 = p2;
		this.byproductAcid1 = bA1; this.byproductAcid2 = bA2; this.byproductAcid3 = bA3;
		this.byproductSolvent1 = bS1; this.byproductSolvent2 = bS2; this.byproductSolvent3 = bS3;
		this.byproductRad1 = bR1; this.byproductRad2 = bR2; this.byproductRad3 = bR3;
	}
}
