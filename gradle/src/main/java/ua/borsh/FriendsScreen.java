package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;

public class FriendsScreen extends Screen {
    private static final int ROWS = 5;
    private String input = "", syncUrl = Emotes.syncUrl(), apiKey = Emotes.syncApiKey(), error = "";
    private int scrollF, scrollO, focused = 1;
    private List<String> friends = List.of(), others = List.of();
    private long refreshed;

    public FriendsScreen() { super(Text.literal("Друзья")); }
    private int left() { return width / 2 - 160; }
    private int top() { return height / 2 - 144; }
    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private void refresh() {
        long now = System.currentTimeMillis();
        if (now - refreshed < 500) return;
        refreshed = now;
        Friends.reloadIfChanged();
        friends = new ArrayList<>(Friends.names());
        friends.sort(Comparator.comparing((String n) -> !Emotes.online(n)).thenComparing(String.CASE_INSENSITIVE_ORDER));
        others = Emotes.nearby();
        scrollF = Math.max(0, Math.min(scrollF, Math.max(0, friends.size() - ROWS)));
        scrollO = Math.max(0, Math.min(scrollO, Math.max(0, others.size() - ROWS)));
    }
    private void add(String name) {
        name = name.trim();
        if (Emotes.usingBorshAccountSync()) {
            if (client.player != null && name.equalsIgnoreCase(client.player.getName().getString())) { error = "Это твой ник"; return; }
            if (name.matches("(?i)BV-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}")) Emotes.addFriendCode(name);
            else if (Friends.NICK.matcher(name).matches()) { if (Friends.has(name)) { error = "Уже в друзьях"; return; } Emotes.addFriendNick(name); }
            else { error = "Введи ник игрока Borsh или код BV-XXXX-XXXX-XXXX"; return; }
            input = ""; error = "Отправлено на сервер Borsh…"; focused = 1; refreshed = 0;
            return;
        }
        if (client.player != null && name.equalsIgnoreCase(client.player.getName().getString())) { error = "Это твой ник"; return; }
        if (!Friends.NICK.matcher(name).matches()) { error = "Ник: 3–16 символов, латиница, цифры и _"; return; }
        if (Friends.has(name)) { error = "Уже в друзьях"; return; }
        Friends.add(name);
        Hud.notify(name + " добавлен локально; для общей синхронизации используй код аккаунта Borsh");
        input = ""; error = ""; focused = 1; refreshed = 0;
    }
    private void saveSync() {
        if (Emotes.configureSync(syncUrl, apiKey)) {
            error = "Настройки сохранены. Подключение Firebase выполняется…";
        } else error = Emotes.syncStatus();
    }
    private void field(DrawContext c, int x, int y, int w, String value, String placeholder, boolean active) {
        Draw.round(c, x, y, w, 18, 6, active ? 0xFF352526 : 0xFF231919);
        Draw.round(c, x, y + 17, w, 1, 1, active ? 0xFFFF7B81 : 0xFF3F3132);
        String shown = value.isEmpty() ? placeholder : (value.length() > 30 ? "…" + value.substring(value.length()-29) : value);
        boolean blink = active && System.currentTimeMillis() / 500 % 2 == 0;
        c.drawTextWithShadow(textRenderer, shown + (blink ? "_" : ""), x + 7, y + 5,
            value.isEmpty() ? 0xFF6F6162 : 0xFFF5F0E6);
    }
    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 48);
        refresh();
        int x = left(), y = top(), accent = 0xFF000000 | Config.color();
        for (int i = 3; i > 0; i--) Draw.round(c, x-i, y-i, 320+i*2, 288+i*2, 12+i, (16*(4-i)) << 24 | Config.color());
        Draw.round(c, x, y, 320, 288, 12, 0xF51A1212);
        Draw.round(c, x, y, 320, 2, 2, 0xFFF4797F);
        c.drawTextWithShadow(textRenderer, "✦ ДРУЗЬЯ", x+12, y+10, accent);
        c.drawTextWithShadow(textRenderer, "косметика и анимации для друзей с Borsh", x+111, y+11, 0xFF7F7273);

        field(c, x+12, y+28, 216, input, Emotes.usingBorshAccountSync() ? "ник или код BV-XXXX-XXXX-XXXX" : "ник игрока", focused==1);
        boolean addHover = in(mx,my,x+232,y+28,76,18);
        Draw.round(c,x+232,y+28,76,18,6,addHover?0xFF453334:0xFF312425);
        c.drawCenteredTextWithShadow(textRenderer,"Добавить",x+270,y+33,0xFFF5F0E6);

        if (Emotes.usingBorshAccountSync()) {
            c.drawTextWithShadow(textRenderer, "АККАУНТ BORSH", x+13, y+56, 0xFFF5A8AC);
            c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth("Твой код: " + Emotes.accountFriendCode(), 295), x+13, y+73, 0xFFFFE3E4);
            c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(Emotes.syncStatus(), 300), x+13, y+91, 0xFF79D7A5);
        } else {
            field(c, x+12, y+51, 216, syncUrl, "Firebase Database URL", focused==2);
            field(c, x+12, y+74, 216, apiKey, "Firebase Web API key", focused==3);
            boolean saveHover = in(mx,my,x+232,y+74,76,18);
            Draw.round(c,x+232,y+74,76,18,6,saveHover?0xFF6F4446:0xFF3F2829);
            c.drawCenteredTextWithShadow(textRenderer,"Сохранить",x+270,y+79,0xFFFFD9DB);
            String status = Emotes.syncStatus();
            int statusColor = Emotes.configured() ? (status.contains("подключена") ? 0xFF79D7A5 : 0xFFF5A8AC) : 0xFFFFC56D;
            c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(status, 300), x+13, y+97, statusColor);
        }
        if (!error.isEmpty()) c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(error, 300), x+13, y+108, 0xFFFFB66E);

        c.drawTextWithShadow(textRenderer, "Мои друзья ("+friends.stream().filter(Emotes::online).count()+"/"+friends.size()+" в сети)", x+12, y+124, 0xFFF5F0E6);
        c.drawTextWithShadow(textRenderer, "Borsh на сервере", x+168, y+124, 0xFFF5F0E6);
        for (int n=0;n<ROWS;n++) {
            int ry=y+138+n*20;
            if (scrollF+n<friends.size()) {
                String name=friends.get(scrollF+n); boolean on=Emotes.online(name), hover=in(mx,my,x+8,ry,148,18);
                Draw.round(c,x+8,ry,148,18,6,hover?0xFF312526:0xFF231919);
                Draw.round(c,x+15,ry+6,6,6,3,on?0xFF61C68A:0xFF5F5253);
                c.drawTextWithShadow(textRenderer,on?Emotes.badged(Text.literal(name)):Text.literal(name),x+27,ry+5,on?0xFFF5F0E6:0xFF8E8B98);
                c.drawTextWithShadow(textRenderer,"×",x+144,ry+5,in(mx,my,x+138,ry,18,18)?0xFFFF5252:0xFF786B6C);
            }
            if (scrollO+n<others.size()) {
                String name=others.get(scrollO+n); boolean hover=in(mx,my,x+164,ry,148,18);
                Draw.round(c,x+164,ry,148,18,6,hover?0xFF312526:0xFF231919);
                c.drawTextWithShadow(textRenderer,Emotes.badged(Text.literal(name)),x+172,ry+5,0xFFF5F0E6);
                c.drawTextWithShadow(textRenderer,"+",x+300,ry+5,hover?accent:0xFF786B6C);
            }
        }
        if (friends.isEmpty()) c.drawTextWithShadow(textRenderer,"Пока никого",x+16,y+143,0xFF5F5253);
        if (others.isEmpty()) {
            String hint=!Emotes.configured()?"Настрой синхронизацию выше":client.getCurrentServerEntry()==null?"Зайди на сервер":"Другие игроки не найдены";
            c.drawTextWithShadow(textRenderer,hint,x+172,y+143,0xFF7F7273);
        }
        String footer = Emotes.usingBorshAccountSync()
            ? "Borsh Account • код друга • косметика и фразы синхронизируются"
            : Emotes.configured() ? "Firebase • локальное добавление по нику"
            : "Войди через Borsh Launcher для общей синхронизации друзей";
        c.drawCenteredTextWithShadow(textRenderer, footer, width/2, y+273, 0xFF77747F);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        int x=left(),y=top();
        if(in(mx,my,x+12,y+28,216,18)){focused=1;return true;}
        if(!Emotes.usingBorshAccountSync() && in(mx,my,x+12,y+51,216,18)){focused=2;return true;}
        if(!Emotes.usingBorshAccountSync() && in(mx,my,x+12,y+74,216,18)){focused=3;return true;}
        if(in(mx,my,x+232,y+28,76,18)){add(input);return true;}
        if(!Emotes.usingBorshAccountSync() && in(mx,my,x+232,y+74,76,18)){saveSync();return true;}
        for(int n=0;n<ROWS;n++){
            int ry=y+138+n*20;
            if(scrollF+n<friends.size()&&in(mx,my,x+138,ry,18,18)){
                String name=friends.get(scrollF+n);
                if (Emotes.usingBorshAccountSync()) Emotes.removeFriendByNick(name); else Friends.remove(name);
                refreshed=0;return true;
            }
            if(scrollO+n<others.size()&&in(mx,my,x+164,ry,148,18)){add(others.get(scrollO+n));return true;}
        }
        return false;
    }
    @Override public boolean mouseScrolled(double mx,double my,double h,double v){
        int step=-(int)Math.signum(v);
        if(mx<width/2.0)scrollF=Math.max(0,Math.min(Math.max(0,friends.size()-ROWS),scrollF+step));
        else scrollO=Math.max(0,Math.min(Math.max(0,others.size()-ROWS),scrollO+step));
        return true;
    }
    @Override public boolean charTyped(char chr,int modifiers){
        if(focused==1){if(input.length()<20&&(chr>='a'&&chr<='z'||chr>='A'&&chr<='Z'||chr>='0'&&chr<='9'||chr=='_'||chr=='-')){input+=Character.toUpperCase(chr);error="";return true;}}
        else if(focused==2){if(syncUrl.length()<220&&chr>=32&&chr<127&&"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:/._-".indexOf(chr)>=0){syncUrl+=chr;return true;}}
        else if(focused==3){if(apiKey.length()<200&&chr>=32&&chr<127&&"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-".indexOf(chr)>=0){apiKey+=chr;return true;}}
        return false;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_V&&Screen.hasControlDown()){String clip=client.keyboard.getClipboard();if(clip!=null)for(char ch:clip.trim().toCharArray())charTyped(ch,0);return true;}
        if(key==GLFW.GLFW_KEY_ESCAPE){client.setScreen(null);return true;}
        if(key==GLFW.GLFW_KEY_BACKSPACE){if(focused==1&&!input.isEmpty())input=input.substring(0,input.length()-1);else if(!Emotes.usingBorshAccountSync()&&focused==2&&!syncUrl.isEmpty())syncUrl=syncUrl.substring(0,syncUrl.length()-1);else if(!Emotes.usingBorshAccountSync()&&focused==3&&!apiKey.isEmpty())apiKey=apiKey.substring(0,apiKey.length()-1);return true;}
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER){if(focused==1)add(input);else if(!Emotes.usingBorshAccountSync()&&focused==3)saveSync();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean shouldPause(){return false;}
}
