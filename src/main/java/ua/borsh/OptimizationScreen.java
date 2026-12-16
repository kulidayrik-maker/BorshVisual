package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Built-in reversible game/video presets, Borsh render budgets and live frame-time monitor. */
public final class OptimizationScreen extends Screen {
    private static final PerformanceOptimizer.Profile[] PROFILES = {
        PerformanceOptimizer.Profile.BALANCED, PerformanceOptimizer.Profile.PERFORMANCE,
        PerformanceOptimizer.Profile.COMPETITIVE, PerformanceOptimizer.Profile.ULTRA,
        PerformanceOptimizer.Profile.EXTREME
    };
    private static final String[] NAMES = {
        "BALANCED · YOUR SETTINGS", "PERFORMANCE", "COMPETITIVE", "ULTRA PERFORMANCE", "EXTREME · MAX FPS"
    };
    public OptimizationScreen() { super(Text.literal("BorshVisual FPS Boost")); }
    private int panelW() { return Math.min(460, width - 24); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return Math.max(8, height / 2 - 181); }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x=left(), y=top(), w=panelW(), accent=0xFF000000|Config.color();
        Draw.round(c,x-4,y-4,w+8,360,17,0x22000000);
        Draw.round(c,x,y,w,360,15,0xF5161113);
        Draw.round(c,x+1,y+1,w-2,1,1,0x77A83B46);
        c.drawTextWithShadow(textRenderer,"BORSH / EXTREME FPS LAB",x+18,y+14,0xFFFF6875);
        c.drawTextWithShadow(textRenderer,"ОПТИМИЗАЦИЯ ИГРЫ + РЕНДЕРА BORSH",x+18,y+31,0xFFEDE5E6);
        c.drawTextWithShadow(textRenderer,PerformanceOptimizer.enabled()?"FPS BOOST: ON":"FPS BOOST: OFF · включи в Utilities",x+18,y+46,
            PerformanceOptimizer.enabled()?0xFF8FE0A5:0xFFFFB0B5);

        int[] colors={0xFF353033,0xFF39272A,0xFF49232A,0xFF5B1D27,0xFF76202D};
        for(int i=0;i<PROFILES.length;i++){
            int by=y+65+i*32; boolean active=PerformanceOptimizer.profile()==PROFILES[i];
            Draw.round(c,x+16,by,w-32,27,8,active?accent:colors[i]);
            c.drawTextWithShadow(textRenderer,NAMES[i],x+28,by+9,active?0xFFFFFFFF:0xFFD8CCCE);
            c.drawTextWithShadow(textRenderer,active?"ACTIVE":"SELECT",x+w-76,by+9,active?0xFFFFFFFF:0xFFAA9295);
        }
        int sy=y+232;
        Draw.round(c,x+16,sy,w-32,25,8,PerformanceOptimizer.smart()?0xFF3B292D:0xFF292326);
        c.drawTextWithShadow(textRenderer,"SMART PERFORMANCE · АДАПТИВНЫЕ ЭФФЕКТЫ",x+28,sy+8,0xFFF0E8E9);
        c.drawTextWithShadow(textRenderer,PerformanceOptimizer.smart()?"ON":"OFF",x+w-54,sy+8,PerformanceOptimizer.smart()?0xFFFF7B85:0xFF9B898B);

        double fps=PerformanceOptimizer.currentFps(), ms=PerformanceOptimizer.averageFrameMs(), low=PerformanceOptimizer.onePercentLowFps();
        c.drawTextWithShadow(textRenderer,String.format(java.util.Locale.US,"AVG FPS %.0f   FRAME %.2f ms   1%% LOW %.0f",fps,ms,low),x+18,y+271,0xFFFFA0A7);
        c.drawTextWithShadow(textRenderer,String.format(java.util.Locale.US,"JAVA HEAP %.0f / %.0f MB",PerformanceOptimizer.heapUsedMb(),PerformanceOptimizer.heapMaxMb()),x+18,y+288,0xFFB7A9AB);
        c.drawTextWithShadow(textRenderer,"Extreme: 6 chunks · FAST · MINIMAL · clouds off · VSync off",x+18,y+307,0xFFD7C5C8);
        c.drawTextWithShadow(textRenderer,"Скрывает доп. HUD/визуалы Borsh; выбранная 3D-косметика остаётся.",x+18,y+322,0xFFAA999C);
        c.drawCenteredTextWithShadow(textRenderer,"ESC — НАЗАД",width/2,y+343,0xFF88797B);
    }

    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button==0){int x=left(),y=top(),w=panelW();
            for(int i=0;i<PROFILES.length;i++){
                int by=y+65+i*32;
                if(mx>=x+16&&mx<x+w-16&&my>=by&&my<by+27){
                    PerformanceOptimizer.setProfile(PROFILES[i]);
                    if(client!=null) PerformanceOptimizer.syncGameOptions(client);
                    return true;
                }
            }
            int sy=y+232;
            if(mx>=x+16&&mx<x+w-16&&my>=sy&&my<sy+25){PerformanceOptimizer.setSmart(!PerformanceOptimizer.smart());return true;}
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){if(key==256){close();return true;}return super.keyPressed(key,scan,mods);}
    @Override public void close(){client.setScreen(new MenuScreen());}
    @Override public boolean shouldPause(){return false;}
}
