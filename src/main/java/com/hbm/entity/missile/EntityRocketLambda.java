package com.hbm.entity.missile;

import com.hbm.main.MainRegistry;
import com.hbm.util.Vec3NT;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

public class EntityRocketLambda extends EntityRocketBase {

	public EntityRocketLambda(World world) {
		super(world, 0);
	}

	public boolean balefireFlame() {
		return false;
	}
	
	@Override
	protected void spawnExhaust(double x, double y, double z) {

		double[] nose = getNose(1F);
		NBTTagCompound data = new NBTTagCompound();
		data.setString("type", "exhaust");
		data.setString("mode", "lambda");
		data.setBoolean("balefire", balefireFlame());
		data.setInteger("count", 1);
		data.setDouble("width", 0);
		data.setDouble("posX", x + nose[0]);
		data.setDouble("posY", y + nose[1]);
		data.setDouble("posZ", z + nose[2]);
		data.setDouble("dirX", -nose[0]);
		data.setDouble("dirY", -nose[1]);
		data.setDouble("dirZ", -nose[2]);
		data.setFloat("opacity", getFade());
		
		MainRegistry.proxy.effectNT(data);
		
		if(this.ticksExisted % 10 == 0) {
	
			Vec3NT vec = new Vec3NT(1, 0, 0);
			vec.rotateAroundYDeg(45 * this.rand.nextInt(8));
			double j = 0.5;
			
			data.setDouble("posX", x - vec.xCoord * j);
			data.setDouble("posY", y - vec.yCoord * j);
			data.setDouble("posZ", z - vec.zCoord * j);
			data.setString("type", "missileContrail");
			data.setFloat("scale", 1F);
			data.setDouble("moX", vec.xCoord * 1);
			data.setDouble("moY", this.motionY - 0.5);
			data.setDouble("moZ", vec.zCoord * 1);
			data.setInteger("maxAge", 60 + rand.nextInt(20));
			if(balefireFlame()) data.setInteger("color", 0x26FF33);
			MainRegistry.proxy.effectNT(data);
		}
	}
}
