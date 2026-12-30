package com.hbm.lib;

public class RefStrings {
	public static final String MODID = "hbm";
	public static final String NAME = "HBM's NTM: Experimental";
	public static final String VERSION = "1.0.27 BETA (5911) r2";
	//HBM's Beta Naming Convention:
	//V T (X)
	//V -> next release version
	//T -> build type
	//X -> days since 10/10/10
	//rN -> our build, bump with mod_build_number to lock out older clients; (X) stays, chunk migrations read it
	public static final String CLIENTSIDE = "com.hbm.main.ClientProxy";
	public static final String SERVERSIDE = "com.hbm.main.ServerProxy";
}
