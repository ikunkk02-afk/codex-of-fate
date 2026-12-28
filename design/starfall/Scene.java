import java.util.Arrays;
import static org.lwjgl.opengl.GL33C.*;

/** One instance per block, all positions in world space. Zero Y size tags a terrain cap. */
final class Scene {
    private float[] data = new float[7*1024];
    private int n, vao, buffer;
    void box(float x,float y,float z,float w,float h,float d,int rgb) {
        if(n+7>data.length)data=Arrays.copyOf(data,data.length*2);
        data[n++]=x;data[n++]=y;data[n++]=z;data[n++]=rgb&0xffffff;
        data[n++]=w;data[n++]=h;data[n++]=d;
    }
    void top(float x,float y,float z,float w,float d,int rgb) { box(x,y,z,w,0,d,rgb); }
    void clear(){n=0;}
    void upload(){
        if(vao==0) {
            vao=glGenVertexArrays(); buffer=glGenBuffers();
            glBindVertexArray(vao);glBindBuffer(GL_ARRAY_BUFFER,buffer);
            glVertexAttribPointer(0,4,GL_FLOAT,false,28,0L);
            glVertexAttribPointer(1,3,GL_FLOAT,false,28,16L);
            glEnableVertexAttribArray(0);glEnableVertexAttribArray(1);
            glVertexAttribDivisor(0,1);glVertexAttribDivisor(1,1);
        }
        glBindBuffer(GL_ARRAY_BUFFER,buffer);
        glBufferData(GL_ARRAY_BUFFER,Arrays.copyOf(data,n),GL_STATIC_DRAW);
    }
    void draw() {glBindVertexArray(vao);glDrawArraysInstanced(GL_TRIANGLES,0,36,n/7);}
    static Scene terrain(boolean crater) {
        Scene scene=new Scene();
        Valley.build(scene,crater);
        System.out.println("After impact "+crater+" / boxes "+scene.n/7);
        scene.upload();return scene;
    }
}
