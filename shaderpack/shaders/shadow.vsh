#version 130

// Entities and block entities have large model faces, so /shadow.gsh subdivides their triangles
// before the shadow map warp; terrain is 1-block and uses shadow_solid/shadow_cutout instead.
#define SUBDIVIDE

#include "/program/shadow.vsh"
