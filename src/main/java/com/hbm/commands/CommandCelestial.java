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
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.RoutePlanner;
import com.hbm.dim.route.RouteResult;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Impact;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;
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
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public class CommandCelestial extends CommandBase {

	@Override
	public String getCommandName() {
		return "ntmcelestial";
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/ntmcelestial list | get <body> | tp <body> | atm <body> set|add <fluid> <atm> | atm <body> clear | temp <body> [set <celsius>|clear] | impact <body> [time] | reset <body> | route <target> [flyby...]";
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
		} else if(args[0].equals("impact")) {
			impact(sender, world, args);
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

		int x = MathHelper.floor_double(player.posX);
		int z = MathHelper.floor_double(player.posZ);
		int y = targetWorld.getTopSolidOrLiquidBlock(x, z);

		player.mountEntity(null);
		OrbitTeleporter.teleport(player, body.dimensionId, player.posX, y, player.posZ, false);

		message(sender, new ChatComponentTranslation("commands.celestial.teleported", body.id), EnumChatFormatting.GREEN);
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

	private void impact(ICommandSender sender, World world, String[] args) {
		if(args.length < 2) {
			usage(sender);
			return;
		}

		CelestialBody body = body(sender, args[1]);
		if(body == null) return;

		long time = args.length >= 3 ? parseTime(args[2]) : world.getTotalWorldTime();
		CelestialState.setTrait(world, body, new CBT_Impact(time));
		message(sender, "Set the impact time of " + body.id + " to " + time, EnumChatFormatting.GREEN);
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

		long nowTick = RouteLaunch.nowTick(world);
		RouteResult now = RoutePlanner.plan(from, target, flybys, nowTick);

		if(!now.valid) {
			message(sender, new ChatComponentTranslation(now.errorKey), EnumChatFormatting.RED);
			return;
		}

		List<String> route = new ArrayList<String>();
		route.add(from.id);
		for(int i = 0; i < flybys.size(); i++) route.add(flybys.get(i).id);
		route.add(target.id);

		message(sender, String.join(" -> ", route), EnumChatFormatting.YELLOW);
		message(sender, "now: " + Math.round(now.deltaV) + " m/s, " + ItemRoutePlate.formatFlight(now.compressedFlightTicks), EnumChatFormatting.GREEN);

		RoutePlanner.ScanResult scan = RoutePlanner.scan(from, target, flybys, nowTick, 200);
		int cheapest = scan.cheapestIndex();
		if(cheapest < 0) {
			message(sender, new ChatComponentTranslation(RouteResult.ERROR_NO_SOLUTION), EnumChatFormatting.RED);
			return;
		}

		long hours = Math.round((scan.departures[cheapest] - nowTick) / (double)RoutePlanner.TICKS_PER_REAL_HOUR);
		message(sender, "cheapest: " + hours + " h from now, " + Math.round(scan.getDeltaV(cheapest)) + " m/s", EnumChatFormatting.GREEN);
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

		if(trait instanceof CBT_Impact) {
			return "impact: " + ((CBT_Impact) trait).time;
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

	private static long parseTime(String value) {
		try {
			return Long.parseLong(value);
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
			return getListOfStringsMatchingLastWord(args, "list", "get", "tp", "atm", "temp", "impact", "reset", "route");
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

		if((args[0].equals("get") || args[0].equals("impact") || args[0].equals("reset")) && args.length == 2) {
			return getListOfStringsFromIterableMatchingLastWord(args, bodyIds());
		}

		return Collections.emptyList();
	}
}
