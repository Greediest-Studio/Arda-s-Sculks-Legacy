package sculk.of.ixra.client.entity;

import com.google.gson.*;
import java.util.*;

/** GeckoLib 4.7 cube baking, in model pixels: X reflected, Y up, Z unchanged. */
public final class LegacyGeoGeometry {
    private static final String[] SIDES = {"west", "east", "north", "south", "up", "down"};
    private static final int[][] QUADS = {{3,2,0,1}, {4,5,7,6}, {2,4,6,0}, {5,3,1,7}, {3,5,4,2}, {0,6,7,1}};
    private static final double[][] NORMALS = {{-1,0,0},{1,0,0},{0,0,-1},{0,0,1},{0,1,0},{0,-1,0}};
    private LegacyGeoGeometry() { }
    public static final class Vertex {
        public final double x,y,z,u,v;
        public final float nx,ny,nz;
        Vertex(double[] point, double u, double v, double[] normal) {
            x=point[0]; y=point[1]; z=point[2]; this.u=u; this.v=v;
            nx=(float)normal[0]; ny=(float)normal[1]; nz=(float)normal[2];
        }
    }
    public static Vertex[] bakeCube(JsonObject cube, double boneInflate, double textureWidth, double textureHeight) {
        double[] sourceOrigin=vector(cube.get("origin")), size=vector(cube.get("size")), pivot=vector(cube.get("pivot")), rotation=vector(cube.get("rotation"));
        pivot[0]*=-1; rotation[0]*=-1; rotation[1]*=-1;
        double inflate=cube.has("inflate")?cube.get("inflate").getAsDouble():boneInflate;
        double x=-(sourceOrigin[0]+size[0])-inflate, y=sourceOrigin[1]-inflate, z=sourceOrigin[2]-inflate;
        double X=x+size[0]+inflate*2, Y=y+size[1]+inflate*2, Z=z+size[2]+inflate*2;
        double[][] points={{x,y,z},{x,y,Z},{x,Y,z},{x,Y,Z},{X,Y,z},{X,Y,Z},{X,y,z},{X,y,Z}};
        boolean mirror=cube.has("mirror")&&cube.get("mirror").getAsBoolean();
        JsonElement uv=cube.has("uv")?cube.get("uv"):new JsonArray(); boolean box=!uv.isJsonObject();
        double[] offset=pair(uv); double sx=Math.floor(size[0]), sy=Math.floor(size[1]), sz=Math.floor(size[2]);
        List<Vertex> vertices=new ArrayList<>(24);
        for(int side=0;side<6;side++) {
            double u,v,w,h; int turn=0;
            if(box) {
                u=offset[0];v=offset[1];
                switch(side) {
                    case 0:u+=sz+sx;v+=sz;w=sz;h=sy;break;
                    case 1:v+=sz;w=sz;h=sy;break;
                    case 2:u+=sz;v+=sz;w=sx;h=sy;break;
                    case 3:u+=sz+sx+sz;v+=sz;w=sx;h=sy;break;
                    case 4:u+=sz;w=sx;h=sz;break;
                    default:u+=sz+sx;v+=sz;w=sx;h=-sz;break;
                }
            } else {
                JsonObject faces=uv.getAsJsonObject(); if(!faces.has(SIDES[side]))continue;
                JsonObject face=faces.getAsJsonObject(SIDES[side]); double[] a=pair(face.get("uv")),b=pair(face.get("uv_size"));
                u=a[0];v=a[1];w=b[0];h=b[1];
                if(face.has("uv_rotation"))turn=Math.floorMod(face.get("uv_rotation").getAsInt()/90,4);
            }
            double left=(mirror?u:u+w)/textureWidth, right=(mirror?u+w:u)/textureWidth, top=v/textureHeight,bottom=(v+h)/textureHeight;
            double[][] tex={{left,top},{right,top},{right,bottom},{left,bottom}};
            int selected=mirror&&side<2?1-side:mirror&&!box&&side>=4?9-side:side;
            double[] normal=NORMALS[side].clone();if(mirror)normal[0]*=-1;normal=rotate(normal,rotation);
            for(int corner=0;corner<4;corner++) {
                double[] point=points[QUADS[selected][corner]].clone();
                for(int axis=0;axis<3;axis++)point[axis]-=pivot[axis];
                point=rotate(point,rotation);for(int axis=0;axis<3;axis++)point[axis]+=pivot[axis];
                double[] texture=tex[(corner+turn)%4];vertices.add(new Vertex(point,texture[0],texture[1],normal));
            }
        }
        return vertices.toArray(new Vertex[0]);
    }
    /** Column-vector Rz * Ry * Rx, matching PoseStack's consecutive Z/Y/X rotations. */
    public static double[] rotate(double[] point,double[] degrees) {
        double x=point[0],y=point[1],z=point[2];
        double a=Math.toRadians(degrees[0]),c=Math.cos(a),s=Math.sin(a), q=y*c-z*s;z=y*s+z*c;y=q;
        a=Math.toRadians(degrees[1]);c=Math.cos(a);s=Math.sin(a);q=x*c+z*s;z=-x*s+z*c;x=q;
        a=Math.toRadians(degrees[2]);c=Math.cos(a);s=Math.sin(a);q=x*c-y*s;y=x*s+y*c;x=q;
        return new double[]{x,y,z};
    }
    static double[] vector(JsonElement value) {
        if(value==null||!value.isJsonArray())return new double[3];JsonArray a=value.getAsJsonArray();return new double[]{a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble()};
    }
    private static double[] pair(JsonElement value) {
        if(value==null||!value.isJsonArray()||value.getAsJsonArray().size()<2)return new double[2];JsonArray a=value.getAsJsonArray();return new double[]{a.get(0).getAsDouble(),a.get(1).getAsDouble()};
    }
}
