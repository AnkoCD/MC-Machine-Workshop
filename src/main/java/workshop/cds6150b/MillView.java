package workshop.cds6150b;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import static workshop.cds6150b.Mill.*;
import workshop.cds6150b.Mill.Drive;

@EventBusSubscriber(modid=Lathe.ID,value=Dist.CLIENT)
final class MillView extends Rig implements BlockEntityRenderer<Drive> {
    static final RenderType SURFACE=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(Lathe.ID,"textures/mill_white.png"));
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(TYPE.get(),ctx->new MillView());}
    @Override public AABB getRenderBoundingBox(Drive d){return new AABB(d.getBlockPos()).inflate(2.2,2.6,1.6);}
    PoseStack ps;
    VertexConsumer out;
    MultiBufferSource buffers;
    int light,overlay;
    boolean hover;
    @Override public void render(Drive d,float delta,PoseStack p,MultiBufferSource src,int l,int ov){
        ps=p;buffers=src;out=src.getBuffer(SURFACE);light=l;overlay=ov;
        hover=MillPanel.active==d&&Minecraft.getInstance().screen==null&&!Minecraft.getInstance().options.hideGui;
        p.pushPose();p.translate(.5,0,.5);p.mulPose(Axis.YP.rotationDegrees(-d.face().toYRot()));
        p.scale((float)U,(float)U,(float)U);
        if(d.s.heat>0)p.translate(Math.sin((d.getLevel().getGameTime()+delta)*2)*d.s.heat*.02,0,0);
        model(d.s,d.rotation+(d.s.run?delta*d.spin():0));
        if(d.s.stock!=null){
            Swarf.mill(d,p.last(),out,l,ov,delta);
            p.translate(-d.s.p[0],d.s.table()+48,-d.s.p[1]);
            if(d.s.head.mounted()){
                double r=d.s.thickness()*.5;
                p.translate(0,r,0);p.mulPose(Axis.XP.rotationDegrees((float)-d.s.head.angle));p.translate(0,-r,0);
            }
            draw(d.s.stock,p,src,l,ov);
        }
        p.popPose();ps=null;buffers=null;out=null;
    }
    @Override void label(String text,double x,double y,double z,float size,int color){
        var f=Minecraft.getInstance().font;ps.pushPose();
        ps.mulPose(m);ps.translate(x,y,z);ps.scale(size,-size,size);
        f.drawInBatch(text,-f.width(text)/2f,0,color,false,ps.last().pose(),buffers,Font.DisplayMode.NORMAL,0,light);
        ps.popPose();out=buffers.getBuffer(SURFACE);
    }
    @Override void face(Vector3f a,Vector3f b,Vector3f c,Vector3f d,int col){
        Vector3f n=new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if(n.lengthSquared()<1e-9)return;
        n.normalize();
        int color=0xff000000|(hover&&key!=null&&key==MillPanel.focus?GOLD:col);
        vertex(a,n,color);vertex(b,n,color);vertex(c,n,color);vertex(d,n,color);
    }
    void vertex(Vector3f v,Vector3f n,int color){
        var pose=ps.last();
        out.addVertex(pose,v.x,v.y,v.z).setColor(color).setUv(.5f,.5f).setOverlay(overlay).setLight(light).setNormal(pose,n.x,n.y,n.z);
    }
    // Merge equal axial runs. Expose only the parts of each wall outside the adjacent intervals.
    // The first edge crosses the section. Extruding it along X (or Z for an end
    // face) gives two copies of each normal, including at the cylinder equator.
    record Face(float x,float y0,float z0,float y1,float z1,float dx,float dz,
                int color,float nx,float ny0,float nz0,float ny1,float nz1) {}
    static final int SAWN=0xffa1b2bd;
    static final class Surface {
        // Split shared vertical edges at identical heights. On a cylinder
        // neighbouring strips end at slightly different Y values. Leaving
        // T-junctions here can leak isolated background pixels while moving.
        record Corner(float x,float z){}
        final java.util.Map<Face,float[]> joints=new java.util.IdentityHashMap<>();
        private void stitch(){
            var levels=new java.util.HashMap<Corner,java.util.TreeSet<Float>>();
            for(var q:rects)if(q.color==SAWN){
                for(int i=0;i<=1;i++){
                    var ys=levels.computeIfAbsent(new Corner(q.x+i*q.dx,q.z0+i*q.dz),v->new java.util.TreeSet<>());
                    ys.add(q.y0);ys.add(q.y1);
                }
            }
            if(levels.isEmpty())return;
            for(var q:rects)if(q.color==SAWN){
                var left=levels.get(new Corner(q.x,q.z0)).subSet(q.y0,true,q.y1,true);
                var right=levels.get(new Corner(q.x+q.dx,q.z0+q.dz)).subSet(q.y0,true,q.y1,true);
                int n=Math.max(left.size(),right.size());
                if(n==2)continue;
                // A repeated last endpoint makes a triangle on the shorter side.
                var heights=new float[2*n];
                var a=left.iterator();var b=right.iterator();
                for(int i=0;i<n;i++){
                    heights[2*i]=a.hasNext()?a.next():q.y1;
                    heights[2*i+1]=b.hasNext()?b.next():q.y1;
                }
                joints.put(q,heights);
            }
        }
        final java.util.List<Face> rects=new java.util.ArrayList<>();
        final int version;
        final boolean round;
        final double center,tolerance;
        final Billet stock;
        final double[] radii;
        private float cardExtent;
        // Bound every projected vertex over the entire yaw sweep, once per
        // workpiece. A fixed scale avoids breathing as the part rotates.
        float cardExtent(){
            if(cardExtent>0)return cardExtent;
            var b=stock;int[] box=b.bounds();
            double cx=(b.edgeX(box[0])+b.edgeX(box[3]))*.5-b.length*.5;
            double cy=(box[2]+box[5])*.0005,cz=(box[1]+box[4])*b.dy*.5-b.width*.5;
            double extent=Math.max(1,Math.max(b.spanX(box[0],box[3]),
                Math.max((box[4]-box[1])*b.dy,(box[5]-box[2])*.001)));
            double pitch=round?.55:.62,s=Math.sin(pitch),c=Math.cos(pitch);
            double sinMax=Math.sin(.84),cosMax=Math.cos(.84);
            double scale=(round?164:125)/extent;
            for(Face f:rects){
                double x=Math.max(Math.abs(f.x-cx),Math.abs(f.x+f.dx-cx));
                double y=Math.max(Math.abs(f.y0-cy),Math.abs(f.y1-cy));
                double z=Math.max(Math.abs(f.z0-cz),Math.abs(f.z1+f.dz-cz));
                double radial=Math.hypot(x,z);
                double depth=round&&x*cosMax>z*sinMax?x*sinMax+z*cosMax:radial;
                if(radial>0)scale=Math.min(scale,97/radial);
                double vertical=c*y+s*depth;
                if(vertical>0)scale=Math.min(scale,53/vertical);
            }
            return cardExtent=(float)(extent*scale);
        }
        Surface(Billet b){
            stock=b;
            version=b.version;round=b.round;center=b.height*.5;
            // Billet samples the middle of each row; a vertex is half a cell
            // from that sample. Allow two micrometres for rounding the heights.
            tolerance=b.dy*.5+.002;
            radii=round?outerRadii(b):null;
            var planes=new SawPlanes(b);
            for(int y=0;y<b.h;y++){
                double z=b.y(y)-b.dy*.5;
                for(int x=0;x<b.w;){
                    int i=y*b.w+x;
                    int[] cell=b.cells[i];if(cell.length==0){x++;continue;}
                    int right=x+1;
                    while(right<b.w&&equal(b,i,i+right-x,y))right++;
                    double a=b.edgeX(x)-b.length*.5,d=b.spanX(x,right);
                    double radius=round?radii[x]:0;
                    int[] prev=y==0?Billet.EMPTY:b.cells[i-b.w],next=y==b.h-1?Billet.EMPTY:b.cells[i+b.w];
                    double top=round?slope(prev,cell,next,true,b.dy):0;
                    double bottom=round?slope(prev,cell,next,false,b.dy):0;
                    for(int k=0;k<cell.length;k++){
                        double height=cell[k]*.001;
                        face(a,height,z,height,z+b.dy,d,0,0,k%2==1?1:-1,0,radius,k==0?bottom:k==cell.length-1?top:0);
                    }
                    wall(cell,x==0?Billet.EMPTY:b.cells[i-1],a,z,0,b.dy,-1,0,0,0,0,planes,x,y);
                    wall(cell,right==b.w?Billet.EMPTY:b.cells[i+right-x],a+d,z,0,b.dy,1,0,0,0,0,planes,right,y);
                    wall(cell,prev,a,z,d,0,0,-1,radius,bottom,top,planes,x,y);
                    wall(cell,next,a,z+b.dy,d,0,0,1,radius,bottom,top,planes,x,y+1);
                    x=right;
                }
            }
            stitch();
        }
        // A part returned to the lathe may have no separate Turn6 profile.
        // Infer its local envelope directly from the remaining material.
        static double[] outerRadii(Billet b){
            double[] radii=new double[b.w];
            if(b.profile!=null){
                int[] out=b.profile.getIntArray("Outer");
                for(int x=0;x<b.w;x++){
                    int i=Math.clamp((int)Math.round((x+.5)*b.dx/Cut.DZ),0,out.length-1);
                    radii[x]=out[i]*.001;
                }
                return radii;
            }
            for(int j=0;j<b.h;j++){
                double z=b.y(j);
                if(Math.abs(z)<=b.dy*.5+1e-8)z=0;
                for(int i=0;i<b.w;i++){
                    int[] c=b.cells[j*b.w+i];if(c.length==0)continue;
                    double h=Math.max(b.zMax*.5-c[0],Billet.top(c)-b.zMax*.5)*.001;
                    radii[i]=Math.max(radii[i],h*h+z*z);
                }
            }
            for(int x=0;x<b.w;x++)radii[x]=Math.sqrt(radii[x]);
            return radii;
        }
        boolean equal(Billet b,int i,int j,int y){
            return java.util.Arrays.equals(b.cells[i],b.cells[j])
                &&(y==0||java.util.Arrays.equals(b.cells[i-b.w],b.cells[j-b.w]))
                &&(y==b.h-1||java.util.Arrays.equals(b.cells[i+b.w],b.cells[j+b.w]));
        }
        // On an indexed flat, horizontal strips and their risers describe one
        // inclined plane. Require matching gradients on both sides of a row
        // so an isolated step (e.g. a keyway edge) stays a sharp corner.
        static double slope(int[] prev,int[] cell,int[] next,boolean upper,double step){
            if(prev.length==0||next.length==0)return 0;
            int a=upper?Billet.top(prev):prev[0],b=upper?Billet.top(cell):cell[0],c=upper?Billet.top(next):next[0];
            if(a==b||b==c||Math.abs((b-a)-(c-b))>2)return 0;
            return (c-a)*.0005/step;
        }
        void wall(int[] c,int[] other,double x,double z,double w,double d,int nx,int nz,
                  double radius,double bottom,double top,SawPlanes planes,int column,int row){
            if(java.util.Arrays.equals(c,other))return;
            int lo=c[0],hi=Billet.top(c);
            var plane=planes.get(column,row,nx,nz,Billet.top(other));
            for(int j=0;j<other.length&&c.length>0;j+=2)c=Billet.subtract(c,other[j],other[j+1]);
            for(int k=0;k<c.length;k+=2){
                // The stepped end and its transverse risers are the same
                // sawn face. Do this before applying any cylinder normals.
                if(plane!=null&&c[k]>=plane.floor()){
                    rects.add(new Face((float)x,(float)(c[k]*.001),(float)z,
                        (float)(c[k+1]*.001),(float)z,(float)w,(float)d,
                        SAWN,plane.nx(),0,plane.nz(),0,plane.nz()));
                    continue;
                }
                double gradient=c[k+1]==hi&&nz*top<0?top:c[k]==lo&&nz*bottom>0?bottom:0;
                face(x,c[k]*.001,z,c[k+1]*.001,z,w,d,nx,0,nz,radius,gradient);
            }
        }
        // The grid exposes a staircase on oblique bores and curved gear flanks.
        // Estimate the direction into the void from the first moment of nearby
        // material in a small ball. Integrate the vertical spans analytically.
        // Only lighting uses this normal. Do not displace any cutting boundary.
        private final Vector3f normal=new Vector3f();
        boolean cutNormal(double x,double y,double z,int nx,int ny,int nz){
            Billet b=stock;
            double r=.625;
            int left=b.col(x-r),right=b.col(x+r),rear=b.row(z-r),front=b.row(z+r);
            if(nx!=0&&(Math.abs(x)+r>=b.length*.5||Math.abs(radii[left]-radii[right])>.25))return false;
            double sx=0,sy=0,sz=0;
            for(int j=rear;j<=front;j++){
                double v=b.y(j)-z;
                for(int i=left;i<=right;i++){
                    double u=b.x(i)-x,q=r*r-u*u-v*v;
                    if(q<=0)continue;
                    int[] cell=b.cells[j*b.w+i];
                    double h=Math.sqrt(q);
                    for(int k=0;k<cell.length;k+=2){
                        double lo=Math.max(-h,cell[k]*.001-y),hi=Math.min(h,cell[k+1]*.001-y);
                        if(hi<=lo)continue;
                        double weight=hi-lo;
                        sx-=u*weight;sy-=(lo+hi)*.5*weight;sz-=v*weight;
                    }
                }
            }
            double len=Math.sqrt(sx*sx+sy*sy+sz*sz);
            if(len<1e-7||sx*nx+sy*ny+sz*nz<.03*len)return false;
            normal.set((float)(sx/len),(float)(sy/len),(float)(sz/len));
            return true;
        }
        void face(double x,double y0,double z0,double y1,double z1,double dx,double dz,
                  int nx,int ny,int nz,double radius,double gradient){
            int color=nx!=0?0xff81919e:round?0xffcad8df:
                ny>0?(y0==center*2?0xffa6b4bf:0xffe2ecf2):ny<0?0xff687582:0xff99a7b2;
            float fx=nx,ny0=ny,nz0=nz,ny1=ny,nz1=nz;
            boolean cylinder=false;
            if(gradient!=0){
                double sign=ny!=0?ny:-Math.signum(nz*gradient);
                double vertical=sign/Math.hypot(1,gradient);
                ny0=ny1=(float)vertical;
                nz0=nz1=(float)(-gradient*vertical);
            }
            double v0=y0-center,v1=y1-center;
            // Analytic normals take precedence on the turned surface.
            if(radius>0&&ny*v0+nz*z0>0){
                double r0=Math.hypot(v0,z0),r1=Math.hypot(v1,z1);
                if(Math.abs(r0-radius)<=tolerance&&Math.abs(r1-radius)<=tolerance){
                    cylinder=true;
                    ny0=(float)(v0/r0);nz0=(float)(z0/r0);
                    ny1=(float)(v1/r1);nz1=(float)(z1/r1);
                }
            }
            if(round&&!cylinder&&gradient==0&&cutNormal(x+dx*.5,(y0+y1)*.5,(z0+z1+dz)*.5,nx,ny,nz)){
                fx=normal.x;ny0=ny1=normal.y;nz0=nz1=normal.z;
                color=0xffcad8df;
            }
            rects.add(new Face((float)x,(float)y0,(float)z0,(float)y1,(float)z1,
                (float)dx,(float)dz,color,fx,ny0,nz0,ny1,nz1));
        }
    }
    static final java.util.LinkedHashMap<Billet,Surface> cache=new java.util.LinkedHashMap<>(8,.75f,true);
    static void draw(Billet b,PoseStack ps,MultiBufferSource src,int l,int ov){
        mesh(b,ps.last(),src.getBuffer(SURFACE),l,ov,false);
    }
    static Surface surface(Billet b){
        var mesh=cache.get(b);
        if(mesh==null||mesh.version!=b.version){
            mesh=new Surface(b);cache.put(b,mesh);
            // A row of simple machines should not invalidate every mesh each
            // frame. Cap dense cuts independently of the number of workstations.
            long faces=0;for(var s:cache.values())faces+=s.rects.size();
            while(cache.size()>1&&(cache.size()>16||faces>900000))
                faces-=cache.pollFirstEntry().getValue().rects.size();
        }
        return mesh;
    }
    static void mesh(Billet b,PoseStack.Pose p,VertexConsumer out,int l,int ov,boolean lathe){
        mesh(b,p,out,l,ov,lathe,0);
    }
    static void mesh(Billet b,PoseStack.Pose p,VertexConsumer out,int l,int ov,boolean lathe,double heat){
        var mesh=surface(b);
        int blend=(int)(255*Math.clamp(heat,0,1));
        if(blend>0)l=(l&~255)|Math.max(l&255,(int)(heat*15)<<4);
        float uv=lathe?.98f:.5f;
        for(var q:mesh.rects){
            int color=q.color;
            if(blend>0){
                int inv=255-blend;
                int r=((color>>16&255)*inv+255*blend)/255;
                int g=((color>>8&255)*inv+(48+blend*98/255)*blend)/255;
                int blue=((color&255)*inv+28*blend)/255;
                color=0xff000000|r<<16|g<<8|blue;
            }
            float[] ys=q.color==SAWN?mesh.joints.get(q):null;
            int end=ys==null?2:ys.length-2;
            for(int j=0;j<end;j+=2)for(int i=0;i<4;i++){
                boolean second=i==1||i==2;
                float x=q.x+(i>=2?q.dx:0),z=(second?q.z1:q.z0)+(i>=2?q.dz:0);
                float y=ys==null?(second?q.y1:q.y0):ys[j+(second?2:0)+(i>=2?1:0)];
                if(lathe){x=(float)((x+b.length/2)*.001);y=(float)((y-b.height/2)*.001);z*=.001f;}
                out.addVertex(p,x,y,z).setColor(color).setUv(uv,uv).setOverlay(ov).setLight(l)
                    .setNormal(p,q.nx,second?q.ny1:q.ny0,second?q.nz1:q.nz0);
            }
        }
    }
    static final java.util.LinkedHashMap<net.minecraft.world.item.component.CustomData,Billet> inventory=new java.util.LinkedHashMap<>(8,.75f,true);
    static Billet preview(net.minecraft.world.item.ItemStack item){
        if(!item.is(PART.get())&&!item.is(Lathe.SHAFT.get()))return null;
        var key=item.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);if(key==null)return null;
        if(inventory.containsKey(key))return inventory.get(key);
        Billet b=Billet.load(key.copyTag());inventory.put(key,b);
        if(inventory.size()>8)inventory.pollFirstEntry();
        return b;
    }
    static void centered(Billet b,PoseStack p,MultiBufferSource src,int l,int ov,float extent){
        int[] a=b.bounds();
        float scale=(float)(extent/Math.max(1,Math.max(b.spanX(a[0],a[3]),Math.max((a[4]-a[1])*b.dy,(a[5]-a[2])*.001))));
        p.pushPose();p.scale(scale,scale,scale);
        p.translate(b.length*.5-(b.edgeX(a[0])+b.edgeX(a[3]))*.5,-(a[2]+a[5])*.0005,b.width*.5-(a[1]+a[4])*b.dy*.5);
        draw(b,p,src,l,ov);p.popPose();
    }
    static void card(GuiGraphics g,Billet b,int mx,int my){
        var f=Minecraft.getInstance().font;
        boolean zoom=net.minecraft.client.gui.screens.Screen.hasControlDown();
        double ratio=zoom?Math.clamp(Math.min((g.guiWidth()-26)/200.,(g.guiHeight()-63)/113.),1,2.4):1;
        int width=(int)(200*ratio),height=(int)(113*ratio),w=width+12,h=height+51;
        int x=zoom?(g.guiWidth()-w)/2:Math.max(1,mx+229<g.guiWidth()?mx+14:mx-220);
        int y=zoom?(g.guiHeight()-h)/2:Math.clamp(my-82,1,Math.max(1,g.guiHeight()-166));
        g.flush();var p=g.pose();p.pushPose();p.translate(x,y,380);
        g.fill(0,0,w,h,Panel.BG);g.fill(0,0,w,2,Panel.ACC);g.fill(6,24,w-6,h-27,0xff08161e);
        g.drawString(f,b.steps!=null?"HB 260 / 长料":b.standard!=null?StockSpec.NAMES[b.standard.shape()]:b.round?"工件  /  轴类":"工件  /  非圆件",9,9,Panel.ACC,false);
        g.drawString(f,b.size()+" mm",93,9,Panel.FG,false);
        g.drawString(f,"余量  "+b.volume()+" mm³",9,h-19,Panel.GOLD,false);
        String hint=zoom?"松开 Ctrl 缩小":"Ctrl 放大";
        g.drawString(f,hint,w-9-f.width(hint),h-19,Panel.ACC,false);
        PartPreview.draw(g,6,24,width,height,0xff08161e,pose->{
            pose.scale(1,-1,1);pose.mulPose(Axis.XP.rotation(b.round?.55f:.62f));
            pose.mulPose(Axis.YP.rotation(b.round?(float)(-.55+.29*Math.sin(net.minecraft.Util.getMillis()*.0008)):(net.minecraft.Util.getMillis()%13000)*.00048332f));
            centered(b,pose,g.bufferSource(),0xf000f0,OverlayTexture.NO_OVERLAY,(float)(ratio*surface(b).cardExtent()));
        });
        p.popPose();
    }
}
