package com.hbm.items.tool;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.SpaceElevatorLinkerPacket;
import com.hbm.saveddata.SpaceElevatorSavedData;
import com.hbm.tileentity.machine.TileEntityMachineSpaceElevator;
import com.hbm.util.CompatExternal;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class ItemSpaceElevatorLinker extends Item {

	public static class ElevatorInfo {

		public String name;
		public int dim;
		public int x;
		public int y;
		public int z;
		public String bodyId;
		public int[] partner;

		public ElevatorInfo(String name, int dim, int x, int y, int z, String bodyId, int[] partner) {
			this.name = name;
			this.dim = dim;
			this.x = x;
			this.y = y;
			this.z = z;
			this.bodyId = bodyId;
			this.partner = partner;
		}

		public boolean at(int dim, int x, int y, int z) {
			return this.dim == dim && this.x == x && this.y == y && this.z == z;
		}
	}

	@Override
	public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
		TileEntity core = CompatExternal.getCoreFromPos(world, x, y, z);

		if(!(core instanceof TileEntityMachineSpaceElevator)) return false;
		if(world.isRemote) return false;

		TileEntityMachineSpaceElevator elevator = (TileEntityMachineSpaceElevator) core;
		int dim = world.provider.dimensionId;
		int cx = core.xCoord;
		int cy = core.yCoord;
		int cz = core.zCoord;

		SpaceElevatorSavedData data = SpaceElevatorSavedData.get();
		data.setName(dim, cx, cy, cz, elevator.name);

		if(player.isSneaking()) {
			int[] list = getList(stack);

			if(!contains(list, dim, cx, cy, cz)) {
				int[] updated = Arrays.copyOf(list, list.length + 4);
				updated[list.length] = dim;
				updated[list.length + 1] = cx;
				updated[list.length + 2] = cy;
				updated[list.length + 3] = cz;
				writeList(stack, updated);
			}

			TileEntityMachineSpaceElevator.chat(player, EnumChatFormatting.GREEN, "item.space_elevator_linker.added");
			return true;
		}

		int[] raw = getList(stack);
		List<ElevatorInfo> infos = new ArrayList<ElevatorInfo>();

		for(int i = 0; i + 3 < raw.length; i += 4) {
			int d = raw[i];
			int px = raw[i + 1];
			int py = raw[i + 2];
			int pz = raw[i + 3];

			String name = data.getName(d, px, py, pz);
			if(name == null) continue;

			infos.add(new ElevatorInfo(name, d, px, py, pz, getBodyId(d, px, pz), data.getPartner(d, px, py, pz)));
		}

		int[] cleaned = new int[infos.size() * 4];
		for(int i = 0; i < infos.size(); i++) {
			ElevatorInfo info = infos.get(i);
			cleaned[i * 4] = info.dim;
			cleaned[i * 4 + 1] = info.x;
			cleaned[i * 4 + 2] = info.y;
			cleaned[i * 4 + 3] = info.z;
		}
		writeList(stack, cleaned);

		ElevatorInfo from = new ElevatorInfo(elevator.name, dim, cx, cy, cz, getBodyId(dim, cx, cz), data.getPartner(dim, cx, cy, cz));
		PacketDispatcher.wrapper.sendTo(new SpaceElevatorLinkerPacket(from, infos), (EntityPlayerMP) player);

		return true;
	}

	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float fX, float fY, float fZ) {
		return CompatExternal.getCoreFromPos(world, x, y, z) instanceof TileEntityMachineSpaceElevator;
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(player.isSneaking() && !world.isRemote) {
			stack.setTagCompound(null);
		}
		return stack;
	}

	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		list.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey(this.getUnlocalizedName() + ".desc1"));
		list.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey(this.getUnlocalizedName() + ".desc2"));
	}

	private static int[] getList(ItemStack stack) {
		return stack.hasTagCompound() ? stack.stackTagCompound.getIntArray("list") : new int[0];
	}

	private static void writeList(ItemStack stack, int[] list) {
		if(!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();
		stack.stackTagCompound.setIntArray("list", list);
	}

	private static boolean contains(int[] list, int dim, int x, int y, int z) {
		for(int i = 0; i + 3 < list.length; i += 4) {
			if(list[i] == dim && list[i + 1] == x && list[i + 2] == y && list[i + 3] == z) return true;
		}
		return false;
	}

	private static String getBodyId(int dim, int x, int z) {
		CelestialBody body = TileEntityMachineSpaceElevator.resolveBody(dim, x, z);
		return body != null ? body.id : "";
	}
}
