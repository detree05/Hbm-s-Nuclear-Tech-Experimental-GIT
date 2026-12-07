package com.hbm.dim.trait;

import java.util.ArrayList;
import java.util.List;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FluidTrait;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

public class CBT_Atmosphere extends CelestialBodyTrait {

	public static final int MAX_FLUIDS = 8;

	public ArrayList<FluidEntry> fluids;

	public static class FluidEntry {

		public FluidType fluid;
		public double pressure;

		public FluidEntry(FluidType fluid, double pressure) {
			this.fluid = fluid;
			this.pressure = pressure;
		}
	}

	public CBT_Atmosphere() {
		fluids = new ArrayList<FluidEntry>();
	}

	public CBT_Atmosphere(FluidType fluid, double pressure) {
		fluids = new ArrayList<FluidEntry>();
		fluids.add(new FluidEntry(fluid, pressure));
	}

	public CBT_Atmosphere and(FluidType fluid, double pressure) {
		fluids.add(new FluidEntry(fluid, pressure));
		return this;
	}

	@Override
	public CBT_Atmosphere copy() {
		CBT_Atmosphere clone = new CBT_Atmosphere();
		for(FluidEntry entry : fluids) {
			clone.fluids.add(new FluidEntry(entry.fluid, entry.pressure));
		}
		return clone;
	}

	// Add to the pressure by incrementing existing fluid entries
	public void add(FluidType fluid, double pressure) {
		for(FluidEntry entry : fluids) {
			if(entry.fluid == fluid) {
				entry.pressure += pressure;
				return;
			}
		}

		fluids.add(new FluidEntry(fluid, pressure));
	}

	// Emit a fluid into the atmosphere. The smallest entry is dropped when the
	// atmosphere already holds the maximum number of distinct fluids.
	public void emit(FluidType fluid, double atm) {
		if(fluid == null || atm <= 0) return;

		for(FluidEntry entry : fluids) {
			if(entry.fluid == fluid) {
				entry.pressure += atm;
				return;
			}
		}

		if(fluids.size() >= MAX_FLUIDS) {
			sortDescending();
			fluids.remove(fluids.size() - 1);
		}

		fluids.add(new FluidEntry(fluid, atm));
	}

	// Remove a fluid from the atmosphere, dropping the entry once it is depleted.
	public boolean consume(FluidType fluid, double atm) {
		for(int i = 0; i < fluids.size(); i++) {
			FluidEntry entry = fluids.get(i);
			if(entry.fluid == fluid) {
				entry.pressure -= atm;
				if(entry.pressure <= 0) fluids.remove(i);
				return true;
			}
		}

		return false;
	}

	// Reduce the total pressure to the given value by proportionally reducing each entry
	public void reduce(double atm) {
		double totalPressure = getPressure();
		if(totalPressure <= 0 || atm >= totalPressure) {
			fluids.clear();
			return;
		}

		double pressureRatio = atm / totalPressure;

		for(FluidEntry entry : fluids) {
			entry.pressure *= pressureRatio;
		}
	}

	public boolean isEmpty() {
		return fluids.isEmpty();
	}

	// Fluid must be above at least .1 millbar to be "present"
	public boolean hasFluid(FluidType fluid) {
		return hasFluid(fluid, 0.0001);
	}

	public boolean hasFluid(FluidType fluid, double abovePressure) {
		for(FluidEntry entry : fluids) {
			if(entry.fluid == fluid) {
				return entry.pressure >= abovePressure;
			}
		}

		return false;
	}

	public boolean hasTrait(Class<? extends FluidTrait> trait) {
		return hasTrait(trait, 0.0001);
	}

	public boolean hasTrait(Class<? extends FluidTrait> trait, double abovePressure) {
		for(FluidEntry entry : fluids) {
			if(entry.pressure >= abovePressure && entry.fluid.hasTrait(trait)) {
				return true;
			}
		}

		return false;
	}

	// Get the highest pressure fluid. This must not mutate the entry list, it may be published
	public FluidType getMainFluid() {
		FluidEntry main = null;
		for(FluidEntry entry : fluids) {
			if(main == null || entry.pressure > main.pressure) main = entry;
		}

		return main != null && main.fluid != null ? main.fluid : Fluids.NONE;
	}

	public void sortDescending() {
		fluids.sort((a, b) -> Double.compare(b.pressure, a.pressure));
	}

	// FluidEntries store PARTIAL pressure, to get the total atmospheric pressure, use this method
	public double getPressure() {
		double pressure = 0;
		for(FluidEntry entry : fluids) {
			pressure += entry.pressure;
		}

		return pressure;
	}

	public double getPressure(FluidType fluid) {
		for(FluidEntry entry : fluids) {
			if(entry.fluid == fluid) {
				return entry.pressure;
			}
		}

		return 0;
	}

	public List<Integer> getFluidColors() {
		List<Integer> colors = new ArrayList<Integer>();
		for(FluidEntry entry : fluids) {
			colors.add(entry.fluid.getColor());
		}
		return colors;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList fluidList = new NBTTagList();
		for(FluidEntry entry : fluids) {
			NBTTagCompound fluidTag = new NBTTagCompound();
			fluidTag.setInteger("type", entry.fluid.getID());
			fluidTag.setDouble("percentage", entry.pressure);
			fluidList.appendTag(fluidTag);
		}
		nbt.setTag("fluids", fluidList);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		fluids = new ArrayList<FluidEntry>();
		NBTTagList fluidList = nbt.getTagList("fluids", Constants.NBT.TAG_COMPOUND);
		for(int i = 0; i < fluidList.tagCount(); i++) {
			NBTTagCompound fluidTag = fluidList.getCompoundTagAt(i);
			FluidType fluid = Fluids.fromID(fluidTag.getInteger("type"));
			double percentage = fluidTag.getDouble("percentage");
			fluids.add(new FluidEntry(fluid, percentage));
		}
	}

	// These methods are for client syncing, the precision loss is intentional
	@Override
	public void writeToBytes(ByteBuf buf) {
		buf.writeInt(fluids.size());
		for(FluidEntry entry : fluids) {
			buf.writeInt(entry.fluid.getID());
			buf.writeFloat((float) entry.pressure);
		}
	}

	@Override
	public void readFromBytes(ByteBuf buf) {
		int size = buf.readInt();
		fluids = new ArrayList<FluidEntry>();
		for(int i = 0; i < size; i++) {
			FluidType fluid = Fluids.fromID(buf.readInt());
			double percentage = buf.readFloat();
			fluids.add(new FluidEntry(fluid, percentage));
		}
	}
}
