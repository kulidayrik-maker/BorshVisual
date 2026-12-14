package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Quick phrase panel with predefined, rate-limited phrases. */
public final class PhraseScreen extends Screen {
    private static final String[] PHRASES = {"Привет!", "GG!", "Пойдём!", "Помоги!", "Спасибо!", "Отличная игра!", "Я здесь.", "Подожди меня.", "Нужна помощь!", "Классный момент!"};
    public PhraseScreen() { super(Text.literal("Быстрые фразы")); }
    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c,mx,my,delta); Draw.snow(c,width,height,22);
        int w=Math.min(360,width-24), x=(width-w)/2, y=Math.max(16,height/2-126);
        Draw.round(c,x,y,w,254,16,0xF51B1111); Draw.round(c,x+12,y+12,w-24,2,2,0xFFFF868C);
        c.drawTextWithShadow(textRenderer,"БЫСТРЫЕ ФРАЗЫ",x+16,y+24,0xFFF4F0FF);
        c.drawTextWithShadow(textRenderer,"Отправляются друзьям с Borsh на этом сервере",x+16,y+40,0xFF978384);
        int bw=(w-40)/2;
        for(int i=0;i<PHRASES.length;i++){int bx=x+12+(i%2)*(bw+8),by=y+62+(i/2)*34;boolean h=mx>=bx&&mx<bx+bw&&my>=by&&my<by+28;
            Draw.round(c,bx,by,bw,28,8,h?0xFF473031:0xFF2B1F20); c.drawCenteredTextWithShadow(textRenderer,PHRASES[i],bx+bw/2,by+10,h?0xFFFFFFFF:0xFFD8D3E5);}
        c.drawCenteredTextWithShadow(textRenderer,"ESC — закрыть",width/2,y+235,0xFF827273);
    }
    @Override public boolean mouseClicked(double mx,double my,int button){int w=Math.min(360,width-24),x=(width-w)/2,y=Math.max(16,height/2-126),bw=(w-40)/2;
        for(int i=0;i<PHRASES.length;i++){int bx=x+12+(i%2)*(bw+8),by=y+62+(i/2)*34;if(mx>=bx&&mx<bx+bw&&my>=by&&my<by+28){Emotes.sayPhrase(PHRASES[i]);close();return true;}}return false;}
    @Override public boolean keyPressed(int key,int scan,int mods){if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){close();return true;}return super.keyPressed(key,scan,mods);}
    @Override public boolean shouldPause(){return false;}
}
