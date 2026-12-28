import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static java.lang.Math.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Standalone camera study. No game runtime, game configuration or save data is opened. */
public class Starfall {
    static final Path DIR=Path.of("design/starfall"), OUT=Path.of("build/starfall");
    static int width,height,emptyVao,sky,land,rock,composite,post,noise,balls,ballCount;
    static Scene intact,broken,props=new Scene();
    static Vector3f eye,aim;
    static Matrix4f vp, inv;
    static float time,fov,roll;
    static Layer world,fx,glow;
    static final float[] hits={12,10.5f,11.05f,11.55f,11.88f,12.11f,12.36f};
    static final float[] radii={36,9,7.5f,10,9,6,5};
    static final float[] starts={3.91f,4.47f,4.97f,5.54f,5.92f,6.12f,6.49f};
    static final Vector3f gate=v(0,181,-130);
    static final Vector3f normal=v(0,-.56,.83).normalize();
    static final Vector3f[] ends={v(0,34,0),v(-66,9,91),v(49,7,114),v(-104,9,-29),v(108,9,18),v(39,6,-27),v(-33,7,12)};
    static final float[] along={0,-53,62,-75,77,17,-13}, high={0,-24,20,24,-19,67,-62};
    static final Vector3f[] rocks=new Vector3f[7];
    static float clamp(float t){return max(0,min(1,t));}
    static float ramp(float a,float b,float t){return clamp((t-a)/(b-a));}
    static float ease(float a,float b,float t){float u=ramp(a,b,t);return u*u*(3-2*u);}
    static Vector3f v(double x,double y,double z){return new Vector3f((float)x,(float)y,(float)z);}
    static float rad(float degrees){return (float)toRadians(degrees);}
    static Vector3f mix(Vector3f a,Vector3f b,float t){return new Vector3f(a).lerp(b,t);}

    static Vector3f breach(int i){
        return new Vector3f(gate).add(along[i],high[i]*.83f,high[i]*.56f);
    }
    static Vector3f position(int i, float t) {
        float u=ramp(starts[i],hits[i],t);
        float cross=ease(0,.54f,u);
        Vector3f at=breach(i).fma(radii[i]*(2.10f*cross-1.06f),normal);
        float a=ramp(.32f,1,u);
        float flight=.14f*a*a+.86f*a*a*a;
        return at.lerp(ends[i],flight);
    }

    // Lenses use vertical field of view, time is in seconds throughout.
    static void camera(float t) {
        roll=0;
        if(t<3.92f) {
            float p=ease(0,3.92f,t);
            eye=v(2.18-1.77*p,17.83+.33*p,212.55-.51*p);
            Vector3f behind=v(.36,17.20,209.37).sub(eye).normalize();
            Vector3f reveal=new Vector3f(gate).sub(eye).normalize();
            aim=behind.lerp(reveal,ease(.69f,3.12f,t)).add(eye);
            fov=46+2*p;
        } else if(t<7.84f) {
            float u=ramp(3.92f,7.84f,t);
            eye=v(-83+48*u,14.+11*u,174-27*u);
            aim=mix(gate,rocks[0],.38f);
            fov=36-10*ease(0,1,u);
        } else if(t<9.93f) {
            float u=ramp(7.84f,9.93f,t);
            eye=v(84.+68*u,171.-89*u,-11.+94*u);
            aim=new Vector3f(rocks[0]).add(0,-5-14*u,0);
            roll=4.2f-7.3f*u;
            fov=43+10*u;
        } else if(t<14.55f) {
            float u=ramp(9.93f,14.55f,t);
            eye=v(19-11*u,18+9*u,221-15*u);
            float h=56-36*ease(10.28f,12.01f,t)+34*ease(12,13.75f,t);
            aim=v(0,h,0);
            fov=40+11*ease(11.84f,12.74f,t);
        } else if(t<17.50f) {
            float u=ramp(14.55f,17.5f,t);
            eye=v(93.-45*u,95+49*u,151.-36*u);
            aim=v(0,18.-53*u,0);
            fov=58;
            roll=2-3*u;
        } else if(t<21.65f) {
            float u=ramp(17.50f,21.65f,t);
            float e=ease(0,1,u);
            double a=.4+1.21*u;
            double r=70-59*e;
            eye=v(r*sin(a),42.-149*e,r*cos(a));
            aim=v(1.-3*u,-51.-81*ease(0,.86f,u),-3.-5*u);
            fov=64+8*ease(0,.65f,u)-16*ease(.68f,1,u);
            roll=-5*(float)sin(PI*u);
        } else {
            float u=ramp(21.65f,24,t);
            eye=v(-14.-29*u,166+128*u,40+53*u);
            aim=v(0,-25,0);
            fov=57;
        }
        float shake = .035f*ease(4,9,t)*(1-ease(12,13,t));
        for(int i=0;i<7;i++) if(t>=hits[i])shake+=(i==0?1.38f:.13f)*exp(-4.8*(t-hits[i]));
        if(t>=13.58f)shake+=.67f*exp(-4.3*(t-13.58f));
        float pan=shake*(float)(sin(49*t)*.66+cos(73*t)*.28);
        float tilt=shake*(float)(sin(53*t)+.27*cos(92*t));
        Matrix4f view=new Matrix4f().rotateZ(rad(roll)).rotateX(rad(tilt)).rotateY(rad(pan))
            .lookAt(eye,aim,v(0,1,0));
        vp=new Matrix4f().perspective(rad(fov),(float)width/height,t<3.92?.067f:.34f,1400).mul(view);
        inv=new Matrix4f(vp).invert();
    }

    static void hero(Scene s,float t){
        float y=16+.37f*ease(1.1f,3,t);
        int cloth=0x35233f, gold=0xd78e38, black=0x161323, red=0x92213b;
        for(int side=-1;side<=1;side+=2) {
            float x=.152f*side;
            s.box(x-.129f,y,209.81f,.26f,.71f,.33f,black);
            s.box(x-.143f,y+.079f,209.8f,.28f,.07f,.36f,gold);
        }
        s.box(-.301f,y+.603f,209.80f,.602f,.787f,.4f,cloth);
        s.box(-.321f,y+.77f,209.78f,.642f,.107f,.44f,gold);
        s.box(-.32f,y+1.36f,209.68f,.64f,.578f,.64f,black);
        s.box(-.344f,y+1.43f,209.75f,.69f,.49f,.592f,cloth);
        s.box(-.359f,y+1.64f,209.66f,.718f,.059f,.698f,gold);
        s.box(-.225f,y+1.945f,209.80f,.45f,.074f,.427f,black);
        for(int row=0;row<15;row++) {
            float u=row/14f, w=.315f+u*.127f;
            float z=210.18f+.245f*u+.235f*u*ease(.6f,2,t)+.041f*u*(float)sin(8*u-5*t);
            s.box(-w,y+1.353f-row*.081f,z,2*w,.082f,.07f,row==14?gold:row%4==3?0x69172f:red);
            for(int side=-1;side<=1;side+=2) s.box(side*(w-.05f),y+1.353f-row*.081f,z+.067f,.033f,.084f,.025f,gold);
            if(row>=2&&row<=8) for(int side=-1;side<=1;side+=2)
                s.box(side*(3-abs(row-5))*.046f-.031f,y+1.353f-row*.081f,z+.071f,.062f,.084f,.022f,gold);
        }
        for(int side=-1;side<=1;side+=2){
            float x=side*.423f, raise=ease(.48f,2.25f,t);
            s.box(x-.12f,y+1.08f,209.24f,.25f,.26f,.84f,black);
            s.box(x-.13f,y+1.115f,209.25f,.27f,.19f+raise*.34f,.255f,gold);
            s.box(x-.144f,y+1.19f,209.82f,.306f,.24f,.407f,0x795d52);
            s.box(x-.167f,y+1.20f,209.81f,.34f,.06f,.43f,gold);
        }
        // The two halves of the grimoire open at the spine. The illuminated
        // strips climb off the pages as the celestial aperture takes over.
        float lift=ease(.20f,1.72f,t);
        float by=y+1.33f+.43f*lift;
        for(int side=-1;side<2;side+=2) {
            for(int leaf=0;leaf<12;leaf++){
                float u=(leaf+.5f)/12, dx=side*u*(.20f+.31f*lift);
                float py=by+u*(.29f-.13f*lift);
                s.box(dx-.024f,py,208.78f,.048f,.064f,.50f,0x611c34);
                s.box(dx-.024f,py+.063f,208.81f,.048f,.029f,.44f,0xffcf6a);
                s.box(dx-.024f,py+.008f,209.27f,.048f,.031f,.019f,0xff9b21);
                if(leaf<11)for(int row=0;row<5;row++){
                    if((leaf+row)%5!=1)s.box(dx-.021f,py+.09f,208.84f+.075f*row,.044f,.011f,.024f,0x88302b);
                }
            }
        }
        for(int i=0;i<55;i++) {
            double a=i*2.4+t*2.3,u=(i*.618+t*.79)%1;
            double r=(.24+.23*u)*lift;
            float k=.022f*(float)sin(PI*u)*lift;
            if(k>.001)s.box((float)cos(a)*(float)r,by+.24f+(float)u*1.23f,209+(float)sin(a)*(float)r,k,k*2,k,0xffbd33);
        }
        for(int i=0;i<64 && t>.32f;i++) {
            double a=.59*t+i*PI/32;
            float r=1.52f*ease(.3f,1.3f,t);
            s.box((float)cos(a)*r,16.04f,210+(float)sin(a)*r,.064f,.017f,.064f,0xffa025);
        }
    }
    static void debris(float t) {
        props.clear();
        if(t<14.55f)hero(props,t);
        Random r=new Random(2543);
        for(int i=0;i<690;i++) {
            float a=r.nextFloat()*6.283f, speed=16+r.nextFloat()*58;
            float age=t-12-r.nextFloat()*.29f;
            float k=.18f+r.nextFloat()*1.33f;
            float height=24+r.nextFloat()*76;
            float dist=9+speed*age;
            float h=height*age-21*age*age;
            if(age>0 && h>0 && h<189)
                props.box((float)sin(a)*dist,h,(float)cos(a)*dist,k,k*.77f,k,i%5==0?0x231825:0xff8f13);
        }
        for(int i=0;i<1450;i++){
            float a=r.nextFloat()*6.283f, dist=r.nextFloat()*82;
            float u=(r.nextFloat()+t*.131f)%1;
            float h=-133+u*231;
            float k=(.035f+.35f*r.nextFloat())*(float)sin(PI*u);
            if(t>=12&&dist<30+.5*h+68)
                props.box((float)sin(a)*dist+u*8,h,(float)cos(a)*dist,k,2.17f*k,k,i%3==0?0xfdd04c:0xff5b19);
        }
        for(int i=0;i<7;i++) if(t>starts[i]+.31f&&t<hits[i]){
            for(int j=0;j<(i==0?155:19);j++){
                float age=(r.nextFloat()+.42f*t)%1;
                Vector3f p=position(i,t-age*.86f);
                float a=r.nextFloat()*6.283f,d=radii[i]*(.94f+.33f*age+r.nextFloat()*.18f);
                float k=(float)sin(PI*age)*radii[i]*(.005f+.023f*r.nextFloat());
                props.box(p.x+d*(float)cos(a),p.y+d*(float)sin(a),p.z-2*age,k,k,k,j%3==1?0x251827:0xff9821);
            }
        }
        props.upload();
    }

    static String source(String name)throws IOException{return Files.readString(DIR.resolve(name));}
    static int compile(int kind,String src){
        int id=glCreateShader(kind);glShaderSource(id,src);glCompileShader(id);
        if(glGetShaderi(id,GL_COMPILE_STATUS)==0) throw new IllegalStateException(glGetShaderInfoLog(id));
        return id;
    }
    static int program(String vert,String frag){
        int p=glCreateProgram();
        glAttachShader(p,compile(GL_VERTEX_SHADER,vert));glAttachShader(p,compile(GL_FRAGMENT_SHADER,frag));
        glLinkProgram(p);
        if(glGetProgrami(p,GL_LINK_STATUS)==0)throw new IllegalStateException(glGetProgramInfoLog(p));
        return p;
    }
    static void mat(int p,String name,Matrix4f m){glUniformMatrix4fv(glGetUniformLocation(p,name),false,m.get(new float[16]));}
    static void vec(int p,String name,Vector3f v){glUniform3f(glGetUniformLocation(p,name),v.x,v.y,v.z);}
    static void one(int p,String name,float v){glUniform1f(glGetUniformLocation(p,name),v);}
    static void bind(int p,String name,int unit,int id){
        glActiveTexture(GL_TEXTURE0+unit);glBindTexture(GL_TEXTURE_2D,id);glUniform1i(glGetUniformLocation(p,name),unit);
    }
    static void use(int p){
        glUseProgram(p);mat(p,"VP",vp);mat(p,"invVP",inv);vec(p,"eye",eye);
        one(p,"time",time);vec(p,"star",rocks[0]);
    }
    static void quad(){glBindVertexArray(emptyVao);glDrawArrays(GL_TRIANGLES,0,3);}
    static int texture(int w,int h,boolean depth){
        int id=glGenTextures();glBindTexture(GL_TEXTURE_2D,id);
        glTexImage2D(GL_TEXTURE_2D,0,depth?GL_DEPTH_COMPONENT32F:GL_RGBA16F,w,h,0,depth?GL_DEPTH_COMPONENT:GL_RGBA,GL_FLOAT,0L);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,depth?GL_NEAREST:GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,depth?GL_NEAREST:GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        return id;
    }
    static class Layer {
        int w,h,fbo,rgb,z;
        Layer(int width,int height,boolean depth){
            w=width;h=height;fbo=glGenFramebuffers();begin();rgb=texture(w,h,false);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,rgb,0);
            if(depth) {z=texture(w,h,true);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_TEXTURE_2D,z,0);}
            if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("FBO");
        }
        void begin(){glBindFramebuffer(GL_FRAMEBUFFER,fbo);glViewport(0,0,w,h);}
    }
    static void init() throws IOException {
        emptyVao=glGenVertexArrays();
        String screen=source("screen.vert");
        sky=program(screen,source("sky.frag"));land=program(source("land.vert"),source("land.frag"));
        post=program(screen,source("post.frag"));composite=program(screen,source("effects.frag"));
        rock=program(source("stone.vert"),source("stone.frag"));
        world=new Layer(width,height,true);fx=new Layer(width,height,false);glow=new Layer(width/4,height/4,false);
        noise=glGenTextures();glBindTexture(GL_TEXTURE_2D,noise);
        Random rnd=new Random(18);byte[] bytes=new byte[65536];rnd.nextBytes(bytes);
        ByteBuffer data=MemoryUtil.memAlloc(131072);
        for(int j=0;j<256;j++)for(int i=0;i<256;i++) data.put(bytes[256*j+i]).put(bytes[256*((j+17)&255)+((i+37)&255)]);
        data.flip();glTexImage2D(GL_TEXTURE_2D,0,GL_RG8,256,256,0,GL_RG,GL_UNSIGNED_BYTE,data);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);MemoryUtil.memFree(data);
        int n=36;float[] vertices=new float[n*n*6*6*3];int ptr=0;
        for(int face=0;face<6;face++) for(int x=0;x<n;x++)for(int y=0;y<n;y++){
            for(int k:new int[]{0,1,2,2,3,0}) {
                float u=2f*(x+(k==1||k==2?1:0))/n-1, v=2f*(y+(k>=2?1:0))/n-1;
                float s=face%2==0?1:-1;
                Vector3f p=switch(face/2){case 0 -> v(s,u*s,v);case 1 -> v(v,s,u*s);default -> v(u*s,v,s);};
                p.normalize();vertices[ptr++]=p.x;vertices[ptr++]=p.y;vertices[ptr++]=p.z;
            }
        }
        ballCount=ptr/3;balls=glGenVertexArrays();glBindVertexArray(balls);
        glBindBuffer(GL_ARRAY_BUFFER,glGenBuffers());glBufferData(GL_ARRAY_BUFFER,vertices,GL_STATIC_DRAW);
        glVertexAttribPointer(0,3,GL_FLOAT,false,12,0L);glEnableVertexAttribArray(0);
        intact=Scene.terrain(false);broken=Scene.terrain(true);
    }

    static void frame(float t){
        time=t;
        for(int i=0;i<7;i++) rocks[i]=position(i,t);
        camera(t);debris(t);
        world.begin();
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE);
        use(sky);quad();
        glEnable(GL_DEPTH_TEST);glEnable(GL_CULL_FACE);
        use(land);(t>=12?broken:intact).draw();props.draw();
        use(rock);glBindVertexArray(balls);
        for(int i=0;i<7;i++) if(t>=starts[i] && t<hits[i]) {
            float s=t-starts[i];
            mat(rock,"Transform",vp);mat(rock,"Spin",new Matrix4f().rotateY(.22f*s+i).rotateX(.16f*s).rotateZ(-.29f*s));
            vec(rock,"Center",rocks[i]);vec(rock,"Gate",breach(i));one(rock,"scale",radii[i]/19.2f);
            glUniform4f(glGetUniformLocation(rock,"Fall"),t*20,0,ease(7.7f,11.9f,t),1);
            glDrawArrays(GL_TRIANGLES,0,ballCount);
        }
        glDisable(GL_CULL_FACE);glDisable(GL_DEPTH_TEST);
        fx.begin();use(composite);
        bind(composite,"scene",0,world.rgb);bind(composite,"depthMap",1,world.z);bind(composite,"Sampler1",2,noise);
        for(int i=0;i<7;i++){
            Vector3f p=rocks[i],b=position(i,t-.48f);
            glUniform4f(glGetUniformLocation(composite,"heads["+i+"]"),p.x,p.y,p.z,radii[i]);
            glUniform4f(glGetUniformLocation(composite,"tails["+i+"]"),b.x-p.x,b.y-p.y,b.z-p.z,hits[i]-t);
            one(composite,"birth["+i+"]",t-starts[i]);
        }
        quad();
        glow.begin();use(post);bind(post,"frame",0,fx.rgb);
        glUniform1i(glGetUniformLocation(post,"mode"),0);quad();
        glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(0,0,width,height);
        bind(post,"glow",1,glow.rgb);glUniform1i(glGetUniformLocation(post,"mode"),1);quad();
        if(glGetError()!=0)throw new IllegalStateException("OpenGL failure @ "+t);
    }

    public static void main(String[] args)throws Exception{
        boolean movie=args[0].equals("movie");
        width=movie?2400:1000;height=movie?1080:450;
        if(!glfwInit())throw new IllegalStateException("No GLFW");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long window=glfwCreateWindow(width,height,"Starfall / Shot Preview",0,0);
        if(window==0)throw new IllegalStateException("Cannot open OpenGL");
        glfwMakeContextCurrent(window);GL.createCapabilities();
        System.out.println(glGetString(GL_RENDERER));init();
        glPixelStorei(GL_PACK_ALIGNMENT,1);
        ByteBuffer pixels=MemoryUtil.memAlloc(width*height*3);byte[] block=new byte[width*height*3];
        Process ffmpeg=null;
        if(movie)ffmpeg=new ProcessBuilder("ffmpeg","-nostdin","-hide_banner","-loglevel","error","-y","-f","rawvideo","-pixel_format","rgb24","-video_size",width+"x"+height,"-framerate","30","-i","pipe:0","-i",OUT.resolve("foley.wav").toString(),"-vf","vflip,scale=1600:720:flags=lanczos,format=yuv420p","-c:v","libx264","-crf","16","-preset","fast","-c:a","aac","-b:a","224k","-movflags","+faststart",OUT.resolve("Starfall.mp4").toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try(OutputStream out=movie?ffmpeg.getOutputStream():Files.newOutputStream(OUT.resolve("test.rgb"))){
            for(int i=0;i<(movie?720:args.length-1);i++) {
                float t=movie?i/30f:Float.parseFloat(args[i+1]);
                frame(t);
                pixels.clear();glReadPixels(0,0,width,height,GL_RGB,GL_UNSIGNED_BYTE,pixels);
                pixels.get(block);out.write(block);
                if(i%90==0)System.out.println("Rendered frame "+i);
                glfwPollEvents();
            }
        }
        if(movie&&ffmpeg.waitFor()!=0)throw new IOException("encode");
        MemoryUtil.memFree(pixels);glfwDestroyWindow(window);glfwTerminate();
    }
}
