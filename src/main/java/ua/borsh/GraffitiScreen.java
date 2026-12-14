package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Original geometric decal presets placed onto the block currently under the crosshair. */
public final class GraffitiScreen extends Screen {
    private static final String[] STAMPS={"Звезда","Сердце","Молния","Руна"};
    private static final String[] ICONS={"✦","♥","ϟ","◇"};
    public GraffitiScreen(){super(Text.literal("Граффити"));}
    @Override public void render(DrawContext c,int mx,int my,float delta){super.render(c,mx,my,delta);Draw.snow(c,width,height,20);int w=284,x=(width-w)/2,y=height/2-76;
        Draw.round(c,x,y,w,152,15,0xF51B1111);Draw.round(c,x+12,y+12,w-24,2,2,0xFFFF868C);
        c.drawTextWithShadow(textRenderer,"ГЕОМЕТРИЧЕСКИЕ МЕТКИ",x+15,y+24,0xFFF4F0FF);
        c.drawTextWithShadow(textRenderer,"Выбери символ — он появится на блоке под прицелом",x+15,y+40,0xFF978384);
        for(int i=0;i<4;i++){int bx=x+14+i*66,by=y+62;boolean h=mx>=bx&&mx<bx+60&&my>=by&&my<by+62;Draw.round(c,bx,by,60,62,9,h?0xFF4E3233:0xFF2B1F20);c.drawCenteredTextWithShadow(textRenderer,ICONS[i],bx+30,by+12,0xFFFFA9AD);c.drawCenteredTextWithShadow(textRenderer,STAMPS[i],bx+30,by+42,0xFFD8D3E5);}
        c.drawCenteredTextWithShadow(textRenderer,"G — открыть • ESC — закрыть",width/2,y+133,0xFF827273);}
    @Override public boolean mouseClicked(double mx,double my,int button){int w=284,x=(width-w)/2,y=height/2-76;for(int i=0;i<4;i++){int bx=x+14+i*66,by=y+62;if(mx>=bx&&mx<bx+60&&my>=by&&my<by+62){Emotes.placeGraffiti(i);close();return true;}}return false;}
    @Override public boolean keyPressed(int key,int scan,int mods){if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){close();return true;}return super.keyPressed(key,scan,mods);}
    @Override public boolean shouldPause(){return false;}
}
