package com.hbm.dim.noise;

import java.util.Random;

public class RandomUtil {

	public static int getRandomInt(Random rand, int intStart, int intEnd) {
		return intStart + rand.nextInt(intEnd - intStart + 1);
	}
}
