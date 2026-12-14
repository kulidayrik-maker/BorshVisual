package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.List;

public class PartyScreen extends Screen {
    private String joinCode = "";
    private String message = "Создай группу или введи код друга";
    private boolean focused;
    public PartyScreen() { super(Text.literal("Party")); }

    private int w() { return Math.min(390, Math.max(280, width - 24)); }
    private int h() { return Math.min(300, Math.max(250, height - 24)); }
    private int x() { return (width - w()) / 2; }
    private int y() { return (height - h()) / 2; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private void button(DrawContext c, int mx, int my, int x, int y, int w, String label, int color) {
        boolean hover = hit(mx, my, x, y, w, 23);
        Draw.round(c, x, y, w, 23, 8, hover ? 0xFF473334 : color);
        c.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + 8, 0xFFF4F0FF);
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 28);
        int x=x(), y=y(), w=w(), h=h();
        Draw.round(c, x-4, y-4, w+8, h+8, 17, 0x18000000);
        Draw.round(c, x, y, w, h, 14, 0xF5180F0F);
        Draw.round(c, x+1, y+1, w-2, 2, 2, 0xFFFF7B81);
        c.drawTextWithShadow(textRenderer, "✦ PARTY", x+16, y+14, 0xFFFFB9BC);
        c.drawTextWithShadow(textRenderer, "Группа, участники и общие метки", x+16, y+30, 0xFF948485);
        String relay = Emotes.configured() ? Emotes.syncStatus() : "Сначала настрой Firebase в разделе Друзья";
        c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(relay, w-32), x+16, y+42,
            Emotes.configured() ? 0xFF83CDA4 : 0xFFFFC477);

        Draw.round(c, x+14, y+58, w-28, 54, 10, 0xFF241A1A);
        c.drawTextWithShadow(textRenderer, "КОД ПРИГЛАШЕНИЯ", x+25, y+68, 0xFF948283);
        c.drawTextWithShadow(textRenderer, Party.displayCode(), x+25, y+85, 0xFFF4F0FF);
        if (Party.active()) button(c,mx,my,x+w-105,y+72,78,"Копировать",0xFF432A2B);
        else button(c,mx,my,x+w-105,y+72,78,"Создать",0xFF432A2B);

        c.drawTextWithShadow(textRenderer, "Войти по коду", x+16, y+125, 0xFFE7E2F0);
        Draw.round(c,x+14,y+140,w-118,23,7,focused?0xFF352526:0xFF241A1A);
        String shown = joinCode.isEmpty() ? "BV-XXXXXX" : joinCode;
        c.drawTextWithShadow(textRenderer, shown + (focused && System.currentTimeMillis()/500%2==0 ? "_" : ""),x+23,y+148,
            joinCode.isEmpty()?0xFF6C5D5E:0xFFF4F0FF);
        button(c,mx,my,x+w-95,y+140,81,"Вступить",0xFF482C2D);

        if (Party.active()) {
            c.drawTextWithShadow(textRenderer, "УЧАСТНИКИ  ·  "+(Party.remoteMemberCount()+1), x+16,y+175,0xFFFFB5B9);
            List<String> members=Party.members();
            // Keep the member preview above the action row on short and scaled windows.
            int availableRows=Math.max(0, Math.min(3, Math.floorDiv(h-48-5-190-15,17)+1));
            int count=Math.min(availableRows,members.size());
            for(int i=0;i<count;i++) {
                int ry=y+190+i*17;
                Draw.round(c,x+15,ry,w-30,15,5,0xFF231919);
                c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(members.get(i),w-54),x+23,ry+4,0xFFDCD7E8);
            }
            int hidden=members.size()-count;
            if(hidden>0) {
                c.drawTextWithShadow(textRenderer,"+ ещё "+hidden,x+23,y+190+count*17,0xFFA79293);
            }
            int bw=Math.min(104,(w-42)/3), gap=8, start=x+(w-(bw*3+gap*2))/2;
            button(c,mx,my,start,y+h-48,bw,Party.ready()?"Не готов":"Готов",0xFF26372F);
            button(c,mx,my,start+bw+gap,y+h-48,bw,"Снять метку",0xFF432A2B);
            button(c,mx,my,start+(bw+gap)*2,y+h-48,bw,"Покинуть",0xFF3B2627);
        } else {
            c.drawTextWithShadow(textRenderer,"Создай Party и отправь код другу.",x+16,y+178,0xFFAAA4B6);
            c.drawTextWithShadow(textRenderer,"Друг вводит этот код на том же сервере.",x+16,y+193,0xFF827273);
            if (Party.hasOwnMarker()) {
                button(c,mx,my,x+16,y+h-48,116,"Снять метку",0xFF432A2B);
            }
        }
        c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(message,w-32),x+16,y+h-18,0xFFAC9394);
        c.drawCenteredTextWithShadow(textRenderer,"Колесо мыши — поставить общую метку · Right Shift — закрыть",width/2,y+h+10,0xFF827273);
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0) return super.mouseClicked(mx,my,button);
        int x=x(),y=y(),w=w(),h=h();
        if(Party.active() && hit(mx,my,x+w-105,y+72,78,23)) {
            client.keyboard.setClipboard(Party.displayCode()); message="Код скопирован"; return true;
        }
        if(!Party.active() && hit(mx,my,x+w-105,y+72,78,23)) {
            Party.create(); message="Отправь код другу"; return true;
        }
        if(hit(mx,my,x+14,y+140,w-118,23)){focused=true;return true;}
        if(hit(mx,my,x+w-95,y+140,81,23)) {
            if(Party.join(joinCode)){message="Ты в группе. Код должен совпадать у друга.";joinCode="";focused=false;}
            else message="Неверный код. Нужно 6 символов A–Z / 2–9";
            return true;
        }
        if(!Party.active() && Party.hasOwnMarker() && hit(mx,my,x+16,y+h-48,116,23)) {
            Party.clearMarker(); message="Метка удалена"; return true;
        }
        if(Party.active()) {
            int bw=Math.min(104,(w-42)/3), by=y+h-48, gap=8;
            int start=x+(w-(bw*3+gap*2))/2;
            if(hit(mx,my,start,by,bw,23)){Party.toggleReady();message=Party.ready()?"Статус: готов":"Статус: не готов";return true;}
            if(hit(mx,my,start+bw+gap,by,bw,23)){Party.clearMarker();message="Метка удалена";return true;}
            if(hit(mx,my,start+(bw+gap)*2,by,bw,23)){Party.leave();message="Ты покинул Party";return true;}
        }
        return super.mouseClicked(mx,my,button);
    }

    @Override public boolean charTyped(char chr,int modifiers) {
        if(!focused) return super.charTyped(chr,modifiers);
        char c=Character.toUpperCase(chr);
        if(joinCode.length()<9 && (c>='A'&&c<='Z'||c>='2'&&c<='9'||c=='-')) {joinCode+=c;message="";return true;}
        return false;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key==GLFW.GLFW_KEY_ESCAPE){client.setScreen(new MenuScreen());return true;}
        if(key==GLFW.GLFW_KEY_BACKSPACE&&focused&&!joinCode.isEmpty()){joinCode=joinCode.substring(0,joinCode.length()-1);return true;}
        if((key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)&&focused){if(Party.join(joinCode)){message="Ты в группе";joinCode="";focused=false;}else message="Неверный код";return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean shouldPause(){return false;}
}
