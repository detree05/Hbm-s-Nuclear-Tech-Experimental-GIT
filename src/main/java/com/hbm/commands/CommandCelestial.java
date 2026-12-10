package com.hbm.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.orbit.OrbitTeleporter;
import com.hbm.dim.route.RoutePlanner;
import com.hbm.dim.route.RouteResult;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.dim.trait.CBT_Terraform;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;
import com.hbm.entity.missile.EntityDropPod;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.util.AstronomyUtil;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public class CommandCelestial extends CommandBase {

	@Override
	public String getCommandName() {
		return "ntmcelestial";
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/ntmcelestial list | get <body> | tp <body> | atm <body> set|add <fluid> <atm> | atm <body> clear | temp <body> [set <celsius>|clear] | terraform <body> [progress|water <0..1>] | reset <body> | route <target> [flyby...]";
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 2;
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		if(args.length == 0) {
			usage(sender);
			return;
		}

		World world = sender.getEntityWorld();

		if(args[0].equals("list")) {
			list(sender, world);
		} else if(args[0].equals("get")) {
			if(args.length < 2) {
				usage(sender);
				return;
			}
			get(sender, world, args[1]);
		} else if(args[0].equals("tp")) {
			if(args.length < 2) {
				usage(sender);
				return;
			}
			teleport(sender, args[1]);
		} else if(args[0].equals("atm")) {
			atmosphere(sender, world, args);
		} else if(args[0].equals("temp")) {
			temperature(sender, world, args);
		} else if(args[0].equals("terraform")) {
			terraform(sender, world, args);
		} else if(args[0].equals("reset")) {
			if(args.length < 2) {
				usage(sender);
				return;
			}
			reset(sender, world, args[1]);
		} else if(args[0].equals("route")) {
			route(sender, world, args);
		} else {
			usage(sender);
		}
	}

	private void list(ICommandSender sender, World world) {
		for(CelestialBody body : CelestialRegistry.all()) {
			String suffix = CelestialState.hasOverride(world, body) ? " (override)" : "";
			message(sender, body.id + suffix, EnumChatFormatting.GREEN);
		}
	}

	private void get(ICommandSender sender, World world, String bodyId) {
		CelestialBody body = body(sender, bodyId);
		if(body == null) return;

		Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits = CelestialState.getTraits(world, body);
		if(traits.isEmpty()) {
			message(sender, body.id + " has no traits", EnumChatFormatting.YELLOW);
			return;
		}

		for(CelestialBodyTrait trait : traits.values()) {
			message(sender, describe(trait), EnumChatFormatting.GREEN);
		}
	}

	private void teleport(ICommandSender sender, String bodyId) {
		if(!(sender instanceof EntityPlayerMP)) {
			message(sender, new ChatComponentTranslation("commands.satellite.should_be_run_as_player"), EnumChatFormatting.RED);
			return;
		}

		CelestialBody body = body(sender, bodyId);
		if(body == null) return;

		if(body.dimensionId == CelestialBody.NO_DIMENSION) {
			message(sender, new ChatComponentTranslation("commands.celestial.no_dimension", body.id), EnumChatFormatting.RED);
			return;
		}

		EntityPlayerMP player = (EntityPlayerMP) sender;
		if(player.dimension == body.dimensionId) {
			message(sender, new ChatComponentTranslation("commands.celestial.already_there", body.id), EnumChatFormatting.RED);
			return;
		}

		WorldServer targetWorld = MinecraftServer.getServer().worldServerForDimension(body.dimensionId);
		if(targetWorld == null) {
			message(sender, new ChatComponentTranslation("commands.celestial.no_dimension", body.id), EnumChatFormatting.RED);
			return;
		}

		int[] spot = findLandingSpot(targetWorld);
		if(spot == null) {
			message(sender, new ChatComponentTranslation("commands.celestial.no_landing", body.id), EnumChatFormatting.RED);
			return;
		}
		player.mountEntity(null);
		OrbitTeleporter.teleport(player, body.dimensionId, spot[0] + 0.5D, spot[1], spot[2] + 0.5D, false);

		message(sender, new ChatComponentTranslation("commands.celestial.teleported", body.id), EnumChatFormatting.GREEN);
	}

	private static int[] findLandingSpot(WorldServer world) {
		int tries = 16;
		// each try moves the random point closer to 0,0 and the last one is 0,0 itself, where the End's main island is
		for(int i = tries - 1; i >= 0; i--) {
			int[] point = EntityDropPod.randomLandingPoint(world.rand);
			int x = point[0] * i / tries;
			int z = point[1] * i / tries;
			// COMPAT(Hodgepodge): preventEntityChunkLoading hands out an empty chunk for an ungenerated chunk during the tick, so the height came back as -1 (below bedrock); loadChunk is not guarded
			world.getChunkProvider().loadChunk(x >> 4, z >> 4);
			int y = groundHeight(world, x, z);
			if(y > 0) return new int[] { x, y, z };
		}
		return null;
	}

	// planets take the top block and worlds under a roof or over the void take the floor of the tallest air gap
	private static int groundHeight(World world, int x, int z) {
		if(!world.provider.hasNoSky) return world.getTopSolidOrLiquidBlock(x, z);

		int height = world.getActualHeight();
		int best = -1;
		int bestRoom = 7;

		for(int y = 1; y < height; y++) {
			if(!world.getBlock(x, y - 1, z).getMaterial().blocksMovement()) continue;

			int room = 0;
			while(y + room < height && world.isAirBlock(x, y + room, z)) room++;

			// a gap needs at least 8 free blocks because tunnels and pockets in the Nether roof are lower than the open cavern, and the End island has the sky above it
			if(room > bestRoom) {
				best = y;
				bestRoom = room;
			}
			y += room;
		}
		return best;
	}

	private void atmosphere(ICommandSender sender, World world, String[] args) {
		if(args.length < 3) {
			usage(sender);
			return;
		}

		CelestialBody body = body(sender, args[1]);
		if(body == null) return;

		String operation = args[2].toLowerCase(Locale.US);

		if(operation.equals("clear")) {
			CelestialState.setTrait(world, body, new CBT_Atmosphere());
			message(sender, "Cleared the atmosphere of " + body.id, EnumChatFormatting.GREEN);
			return;
		}

		if(!operation.equals("set") && !operation.equals("add")) {
			usage(sender);
			return;
		}

		if(args.length < 5) {
			usage(sender);
			return;
		}

		FluidType fluid = fluid(sender, args[3]);
		if(fluid == null) return;

		double pressure = parseAtmosphere(args[4]);
		if(pressure < 0) {
			message(sender, "Atmospheric pressure cannot be negative", EnumChatFormatting.RED);
			return;
		}

		if(operation.equals("set")) {
			CelestialState.setTrait(world, body, new CBT_Atmosphere(fluid, pressure));
			message(sender, "Set the atmosphere of " + body.id + " to " + fluid.getName() + " " + pressure + " atm", EnumChatFormatting.GREEN);
		} else {
			CelestialState.edit(world, body, CBT_Atmosphere.class, atmosphere -> atmosphere.add(fluid, pressure));
			message(sender, "Added " + pressure + " atm of " + fluid.getName() + " to " + body.id, EnumChatFormatting.GREEN);
		}
	}

	private void temperature(ICommandSender sender, World world, String[] args) {
		if(args.length < 2) {
			usage(sender);
			return;
		}

		CelestialBody body = body(sender, args[1]);
		if(body == null) return;

		if(args.length >= 3) {
			String operation = args[2].toLowerCase(Locale.US);

			if(operation.equals("clear")) {
				CelestialState.removeTrait(world, body, CBT_Temperature.class);
				message(sender, "Cleared the temperature pin of " + body.id, EnumChatFormatting.GREEN);
				return;
			}

			if(operation.equals("set")) {
				if(args.length < 4) {
					usage(sender);
					return;
				}

				float celsius = parseTemperature(args[3]);
				CelestialState.setTrait(world, body, new CBT_Temperature(celsius));
				message(sender, "Set the temperature pin of " + body.id + " to " + celsius + " C", EnumChatFormatting.GREEN);
				return;
			}

			usage(sender);
			return;
		}

		CBT_Temperature pin = CelestialState.getTrait(world, body, CBT_Temperature.class);
		message(sender, body.id + ": " + (pin != null ? "pin " + pin.degrees + " C" : "physics"), EnumChatFormatting.GREEN);
		message(sender, "base: " + CBT_Temperature.getBaseTemperature(world, body) + " C", EnumChatFormatting.GREEN);
		message(sender, "greenhouse: " + CBT_Temperature.calculateGreenhouse(world, body) + " K", EnumChatFormatting.GREEN);
		message(sender, "geothermal: " + CBT_Temperature.calculateGeothermalOffset(body) + " K", EnumChatFormatting.GREEN);

		if(body.isStandalone()) {
			message(sender, "distance: n/a (standalone)", EnumChatFormatting.GREEN);
		} else {
			double distanceKm = OrbitalMechanics.calculateDistanceFromStar(world, body);
			message(sender, "distance: " + (distanceKm / AstronomyUtil.KM_IN_AU) + " AU", EnumChatFormatting.GREEN);
		}

		if(CelestialRegistry.getBody(world) == body) {
			int x = sender.getPlayerCoordinates().posX;
			int y = sender.getPlayerCoordinates().posY;
			int z = sender.getPlayerCoordinates().posZ;
			message(sender, "current: " + CBT_Temperature.getCurrentTemperature(world, body, x, y, z) + " C at your position", EnumChatFormatting.GREEN);
		}
	}

	private void terraform(ICommandSender sender, World world, String[] args) {
		if(args.length < 2) {
			usage(sender);
			return;
		}

		CelestialBody body = body(sender, args[1]);
		if(body == null) return;

		if(!CBT_Terraform.isTerraformable(body)) {
			message(sender, "Terraforming is not allowed on '" + body.id + "'", EnumChatFormatting.RED);
			return;
		}

		CBT_Terraform terraform = CelestialState.getTrait(world, body, CBT_Terraform.class);
		float progress = terraform != null ? terraform.progress : 0.0F;
		float water = terraform != null ? terraform.water : 0.0F;

		if(args.length < 3) {
			message(sender, body.id + ": progress " + progress + ", water " + water, EnumChatFormatting.GREEN);
			message(sender, "growth allowed: " + (CBT_Terraform.isGrowthAllowed(world, body) ? "yes" : "no"), EnumChatFormatting.GREEN);
			return;
		}

		String field = args[2].toLowerCase(Locale.US);
		if((!field.equals("progress") && !field.equals("water")) || args.length < 4) {
			usage(sender);
			return;
		}

		float value = (float) parseDoubleBounded(sender, args[3], 0.0D, 1.0D);
		if(field.equals("progress")) {
			progress = value;
		} else {
			water = value;
		}

		CBT_Terraform.set(world, body, progress, water);
		message(sender, "Set " + field + " of " + body.id + " to " + value, EnumChatFormatting.GREEN);
	}

	private void reset(ICommandSender sender, World world, String bodyId) {
		CelestialBody body = body(sender, bodyId);
		if(body == null) return;

		CelestialState.reset(world, body);
		message(sender, "Reset " + body.id + " to its default traits", EnumChatFormatting.GREEN);
	}

	private void route(ICommandSender sender, World world, String[] args) {
		if(args.length < 2) {
			usage(sender);
			return;
		}

		CelestialBody from = CelestialRegistry.getBody(world);
		if(from == null) {
			message(sender, "Cannot determine the celestial body of this dimension", EnumChatFormatting.RED);
			return;
		}

		CelestialBody target = body(sender, args[1]);
		if(target == null) return;

		List<CelestialBody> flybys = new ArrayList<CelestialBody>();
		for(int i = 2; i < args.length; i++) {
			CelestialBody flyby = body(sender, args[i]);
			if(flyby == null) return;
			flybys.add(flyby);
		}

		RouteResult result = RoutePlanner.plan(from, target, flybys);

		if(!result.valid) {
			message(sender, new ChatComponentTranslation(result.errorKey), EnumChatFormatting.RED);
			return;
		}

		List<String> route = new ArrayList<String>();
		route.add(from.id);
		for(int i = 0; i < flybys.size(); i++) route.add(flybys.get(i).id);
		route.add(target.id);

		message(sender, String.join(" -> ", route), EnumChatFormatting.YELLOW);
		message(sender, Math.round(result.deltaV) + " m/s, " + ItemRoutePlate.formatFlight(result.compressedFlightTicks), EnumChatFormatting.GREEN);
	}

	private static String describe(CelestialBodyTrait trait) {
		if(trait instanceof CBT_Atmosphere) {
			CBT_Atmosphere atmosphere = (CBT_Atmosphere) trait;
			if(atmosphere.isEmpty()) return "atmosphere: empty";

			StringBuilder builder = new StringBuilder("atmosphere:");
			for(CBT_Atmosphere.FluidEntry entry : atmosphere.fluids) {
				builder.append(' ').append(entry.fluid.getName()).append(' ').append(entry.pressure).append(" atm,");
			}
			return builder.substring(0, builder.length() - 1);
		}

		if(trait instanceof CBT_Temperature) {
			return "temperature: " + ((CBT_Temperature) trait).degrees + " C";
		}

		String name = CelestialTraitRegistry.nameOf(trait.getClass());
		return (name != null ? name : trait.getClass().getSimpleName()) + ": " + trait;
	}

	private static CelestialBody body(ICommandSender sender, String id) {
		CelestialBody body = CelestialRegistry.byId(id);
		if(body == null) message(sender, "Unknown celestial body '" + id + "'", EnumChatFormatting.RED);
		return body;
	}

	private static FluidType fluid(ICommandSender sender, String name) {
		FluidType fluid = Fluids.fromName(name.toUpperCase(Locale.US));
		if(fluid == Fluids.NONE) {
			message(sender, "Unknown fluid '" + name + "'", EnumChatFormatting.RED);
			return null;
		}
		return fluid;
	}

	private static double parseAtmosphere(String value) {
		try {
			return Double.parseDouble(value);
		} catch(NumberFormatException ex) {
			throw new CommandException("commands.generic.num.invalid", value);
		}
	}

	private static float parseTemperature(String value) {
		try {
			return Float.parseFloat(value);
		} catch(NumberFormatException ex) {
			throw new CommandException("commands.generic.num.invalid", value);
		}
	}

	private void usage(ICommandSender sender) {
		message(sender, getCommandUsage(sender), EnumChatFormatting.YELLOW);
	}

	private static void message(ICommandSender sender, String text, EnumChatFormatting color) {
		message(sender, new ChatComponentText(text), color);
	}

	private static void message(ICommandSender sender, IChatComponent text, EnumChatFormatting color) {
		text.getChatStyle().setColor(color);
		sender.addChatMessage(text);
	}

	private static List<String> dimensionBodyIds() {
		List<String> ids = new ArrayList<String>();
		for(CelestialBody body : CelestialRegistry.all()) {
			if(body.dimensionId != CelestialBody.NO_DIMENSION) ids.add(body.id);
		}
		return ids;
	}

	private static List<String> bodyIds() {
		List<String> ids = new ArrayList<String>();
		for(CelestialBody body : CelestialRegistry.all()) {
			ids.add(body.id);
		}
		return ids;
	}

	private static List<String> terraformableBodyIds() {
		List<String> ids = new ArrayList<String>();
		for(CelestialBody body : CelestialRegistry.all()) {
			if(CBT_Terraform.isTerraformable(body)) ids.add(body.id);
		}
		return ids;
	}

	private static List<String> fluidNames() {
		List<String> names = new ArrayList<String>();
		for(FluidType fluid : Fluids.getAll()) {
			names.add(fluid.getName());
		}
		return names;
	}

	@SuppressWarnings("rawtypes")
	@Override
	public List addTabCompletionOptions(ICommandSender sender, String[] args) {
		if(args.length == 1) {
			return getListOfStringsMatchingLastWord(args, "list", "get", "tp", "atm", "temp", "terraform", "reset", "route");
		}

		if(args[0].equals("route") && args.length >= 2) {
			return getListOfStringsFromIterableMatchingLastWord(args, bodyIds());
		}

		if(args[0].equals("tp") && args.length == 2) {
			return getListOfStringsFromIterableMatchingLastWord(args, dimensionBodyIds());
		}

		if(args[0].equals("temp")) {
			if(args.length == 2) {
				return getListOfStringsFromIterableMatchingLastWord(args, bodyIds());
			}
			if(args.length == 3) {
				return getListOfStringsMatchingLastWord(args, "set", "clear");
			}
			return Collections.emptyList();
		}

		if(args[0].equals("terraform")) {
			if(args.length == 2) {
				return getListOfStringsFromIterableMatchingLastWord(args, terraformableBodyIds());
			}
			if(args.length == 3) {
				return getListOfStringsMatchingLastWord(args, "progress", "water");
			}
			return Collections.emptyList();
		}

		if(args[0].equals("atm")) {
			if(args.length == 2) {
				return getListOfStringsFromIterableMatchingLastWord(args, bodyIds());
			}
			if(args.length == 3) {
				return getListOfStringsMatchingLastWord(args, "set", "add", "clear");
			}
			if(args.length == 4 && (args[2].equalsIgnoreCase("set") || args[2].equalsIgnoreCase("add"))) {
				return getListOfStringsFromIterableMatchingLastWord(args, fluidNames());
			}
			return Collections.emptyList();
		}

		if((args[0].equals("get") || args[0].equals("reset")) && args.length == 2) {
			return getListOfStringsFromIterableMatchingLastWord(args, bodyIds());
		}

		return Collections.emptyList();
	}
}
