package star;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.*;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.network.*;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.*;
import net.minecraft.client.util.*;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.particle.ParticleTypes;
import com.mojang.authlib.GameProfile;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.*;
import static star.Table.*;

public final class Client implements ClientModInitializer {
    static MinecraftClient mc(){return MinecraftClient.getInstance();}
    static View view;
    static int scope;
    static net.minecraft.util.Hand cardHand;
    static boolean quickBoard;
    static Survival.Nearby empty(){return new Survival.Nearby(Map.of(),"",false,false,0,"",0);}
    static Survival.Nearby near=empty();
    static void openCard(){
        var hand=cardHand;cardHand=null;
        var stack=mc().player.getStackInHand(hand);
        if(!stack.isOf(RoleCard.ITEM))return;
        String key=RoleCard.link(stack);
        Actor a=cardDefault(view,key,selected);aim=null;
        if(quickBoard&&a!=null&&a.npc&&!key.isEmpty()){
            if(!view.can(a)||!Summons.controls(a,view.me,view.gm)){
                tell("這是怪物卡，需要 DM 手冊與權限。自己的法術夥伴請按 B → 召喚物。");return;
            }
            send(G.toJson(new Cmd("summon",view.rev,a.id,0,0,hand.ordinal(),0,"","")));return;
        }
        if(a!=null)selected=a.id;
        var d=new Desk();mc().setScreen(d);
        d.folio.hand=hand.ordinal();
        d.sheetMode=true;
        d.go(9);
        if(key.isEmpty()){d.sheet.blank=true;d.focusInput();}
        else if(a==null)d.folio.missing=key;
    }
    static int joined;static boolean waiting;
    static String selected="",notice="";
    static long until,born;
    static Fx fx;
    static KeyBinding open,aimKey,quickKey;static Aim aim;
    static Map<String,Identifier> textures=new HashMap<>();

    static List<Catalog.Card> cards=new ArrayList<>();
    static class Options {int detail=2,distance=40;boolean darkPaper=true,hoverTips=true,onlyReady=false;Set<String> pins=new LinkedHashSet<>();boolean actors=true,names=true,flash=true,chat=true,grid=true,faces=true,terrain=false,portraits=true;}
    static Options prefs=new Options();
    static Path settings(){return mc().runDirectory.toPath().resolve("config/startable.json");}
    static void savePrefs(){
        try{Files.createDirectories(settings().getParent());Files.writeString(settings(),G.toJson(prefs));}
        catch(Exception e){tell("無法儲存個人偏好");}
    }
    static void tell(String message){
        if(ZoneChat.active()&&mc().player!=null)ZoneChat.notice(message);
        notice=message;until=System.currentTimeMillis()+4400;
        if(mc().player!=null&&!(mc().currentScreen instanceof Desk))mc().player.sendMessage(Text.literal("MCVTT · "+message),false);
    }
    static void send(String data){
        if(!ClientPlayNetworking.canSend(Host.Wire.ID)){tell("連線版本不符，請確認雙方都安裝 MCVTT 0.23.0");return;}
        if(data.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>29500){tell("單筆超過 29 KB，請拆分動作");return;}
        ClientPlayNetworking.send(new Host.Wire(data));
    }
    static Path catalogFile(){return mc().runDirectory.toPath().resolve("startable/catalog.json");}
    static void loadCards(){
        try{
            var p=catalogFile();if(!Files.isRegularFile(p))return;
            if(Files.size(p)>16777216)throw new IllegalArgumentException("圖鑑過大");
            var loaded=G.fromJson(Files.readString(p),Catalog.Card[].class);
            if(loaded!=null&&loaded.length<=2000)cards.addAll(Arrays.asList(loaded));
        }catch(Exception e){System.err.println("MCVTT: local catalog load failed "+e);}
    }
    static void saveCards(){
        try{
            var p=catalogFile();String json=G.toJson(cards);
            check(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<16777216,"本機圖鑑超過 16 MB");
            if(Files.exists(p))Files.copy(p,p.resolveSibling("catalog.bak"),StandardCopyOption.REPLACE_EXISTING);
            Storage.replace(p,json);
        }catch(Exception e){tell("圖鑑暫存於本次執行，未寫入磁碟");}
    }
    static void clear(){
        for(var tex:textures.values())mc().getTextureManager().destroyTexture(tex);
        Trail.active=null;near=empty();ZoneChat.clear();WorldMap.clear();MonsterView.clear();NativeChat.clear();SaveDialog.deferred="";ReactionDialog.shown="";ReactionDialog.clock=null;cardHand=null;Wardrobe.clear();FormulaScreen.recent.clear();CardArt.clear();DieRender.clear();textures.clear();view=null;aim=null;scope=0;joined=0;waiting=false;selected="";fx=null;until=0;
    }
    static void showLines(List<Entry> list){
        if(mc().player!=null)for(Entry line:list)NativeChat.display(line);
    }
    static void receive(String data){
        String body=data.substring(1);
        switch(data.charAt(0)){
            case 'A' -> WorldMap.receive(G.fromJson(body,Zones.Atlas.class));
            case 'Z' -> ZoneChat.refresh(G.fromJson(body,Zones.ListView.class));
            case 'J' -> ZoneChat.receive(G.fromJson(body,Zones.Message.class));
            case 'N' -> ZoneChat.notice(body);
            case 'K' -> {
                ZoneChat.select(body,false);
                if(mc().currentScreen instanceof ZoneScreen s)s.close();
                ZoneChat.notice("RP 空間已建立，已切至場內");
            }
            case 'H' -> {
                if(view!=null&&view.gm){
                    aim=null;Trail.active=null;
                    if(body.isEmpty())mc().setScreen(new Handbook(0));
                    else if(view.can(view.get(body)))QuickActions.open(view.get(body));
                }
            }
            case 'Y' -> near=G.fromJson(body,Survival.Nearby.class);
            case 'T' -> DieRender.receive(body);
            case 'M' -> {if(mc().currentScreen instanceof AlbumScreen screen)screen.reply(body,false);else tell(body);}
            case 'E' -> {if(mc().currentScreen instanceof SaveDialog box)box.sent=false;if(mc().currentScreen instanceof AlbumScreen screen)screen.reply(body,true);else tell(body);}
            case 'P' -> CardArt.receive(body);
            case 'B' -> {
                Actor b=view==null?null:view.get(body);
                if(b!=null&&view.can(b)&&mc().currentScreen instanceof Desk d){
                    d.folio.reset();d.choose(b);d.sheet.blank=false;d.sheet.tab=0;d.go(9);tell("手牌已綁定 · "+b.name);
                }
            }
            case 'S' -> {
                String key=body.substring(0,36);if(textures.containsKey(key)||textures.size()>=100)return;
                byte[] bytes=Base64.getDecoder().decode(body.substring(36));if(bytes.length!=16384)return;
                textures.put(key,Wardrobe.texture(bytes));
            }
            case 'R' -> {
                if(view!=null&&view.get(body)!=null&&body.equals(view.playing.get(view.me))){
                    selected=body;NativeChat.mode=0;
                    if(mc().currentScreen instanceof Desk||mc().currentScreen instanceof Handbook||mc().currentScreen instanceof StartScreen||mc().currentScreen instanceof AlbumScreen)mc().setScreen(null);
                    tell("扮演 "+Wardrobe.display(mc().player.getUuid())+" · F5 看外觀，右鍵角卡可恢復");
                }
            }
            case 'W' -> {
                if(mc().currentScreen instanceof Desk d&&d.page==12&&d.folio.look.id.equals(body)){
                    d.folio.look.reset();d.go(9);
                }
                tell("已儲存角色 Skin 和體型");
            }
            case 'L' -> {
                if(view==null){send("?");return;}
                var lines=Arrays.asList(G.fromJson(body,Entry[].class));
                Delta.append(view,lines);showLines(lines);
            }
            case 'V','D' -> {
                View old=view;
                if(data.charAt(0)=='V'){
                    view=G.fromJson(body,View.class);
                    if(old!=null&&old.scene.equals(view.scene))showLines(view.log.stream().filter(e->!old.log.contains(e)).toList());
                }
                else {
                    var patch=G.fromJson(body,Delta.Patch.class);
                    try{view=Delta.merge(old,patch);}catch(IllegalArgumentException invalid){send("?");return;}
                    showLines(patch.append());
                }
                MonsterView.index();
                if(old!=null&&old.playing.containsKey(view.me)&&!view.playing.containsKey(view.me)&&NativeChat.mode==0)NativeChat.mode=1;
                if(view.party!=null&&(old==null||old.party==null||!old.party.invitations().containsAll(view.party.invitations()))&&!view.party.invitations().isEmpty())
                    tell("收到 DM 邀請 · 按 V → DM 與封鎖，選擇同意、拒絕或封鎖");
                boolean switched=old!=null&&!Objects.equals(old.scene,view.scene);
                boolean changed=switched||view.get(selected)==null;
                if(changed)selected=view.actors.stream().filter(a->a.owner.equals(view.me)).findFirst().or(()->view.actors.stream().findFirst()).map(a->a.id).orElse("");

                for(Actor b:view.actors)if(view.can(b)&&!b.requester.isEmpty()&&old!=null&&old.get(b.id)!=null&&!b.requester.equals(old.get(b.id).requester))
                    tell(b.name+" 有接手申請，請開啟隨身卡");
                if(switched)fx=null;
                if(mc().currentScreen instanceof Desk screen)screen.updated(old,changed);
                if(mc().currentScreen instanceof RollDialog modal&&modal.parent instanceof Desk sheet)sheet.updated(old,changed);
                if(mc().currentScreen instanceof FormulaScreen f&&f.parent instanceof Desk d)d.updated(old,changed);
                if(old!=null&&view.busy&&!old.busy)tell(view.waitingSaves>0?"等待玩家擲豁免":view.gm?"有待裁定動作，請開啟主持頁":"等待主持人裁定");
            }
            case 'F' -> {fx=G.fromJson(body,Fx.class);born=System.currentTimeMillis();}
        }
    }
    static boolean same(){return view!=null&&mc().world!=null;}
    static void draw(WorldRenderContext ctx){
        DieRender.draw(ctx);
        if(!same()||ctx.consumers()==null||ctx.matrixStack()==null)return;
        ZoneChat.outline(ctx);
        if(Trail.active!=null)Trail.active.draw(ctx);else if(aim!=null)aim.draw(ctx);else if(mc().currentScreen instanceof AimPanel panel)panel.preview.draw(ctx);
    }
    static void animate(){
        if(fx==null||!same()||prefs.detail==0||!prefs.flash||mc().player==null)return;
        double t=(System.currentTimeMillis()-born)/1000d;
        if(t>1.3){fx=null;return;}
        Actor a=view.get(fx.src());if(a==null)return;
        for(String id:fx.targets()){
            Actor b=view.get(id);if(b==null)continue;
            var from=near.spots().get(a.id);var to=near.spots().get(id);if(from==null||to==null)continue;
            double k=Math.min(1,t*2.3),x=.5+from.x()+(to.x()-from.x())*k,y=from.y()+(to.y()-from.y())*k+.8+Math.sin(k*Math.PI)*1.2,z=.5+from.z()+(to.z()-from.z())*k;
            if(mc().player.squaredDistanceTo(x,y,z)>prefs.distance*prefs.distance)continue;
            if(t>.44){x+=Math.cos(t*12)*.5;z+=Math.sin(t*12)*.5;y+=t-.5;}
            mc().world.addParticle(fx.heal()?ParticleTypes.HAPPY_VILLAGER:fx.type()==1?ParticleTypes.FLAME:fx.type()==2?ParticleTypes.SNOWFLAKE:ParticleTypes.END_ROD,x,y,z,0,.02,0);
            if(prefs.detail==1)break;
        }
    }
    public static boolean canLift(){return near.canLift();}
    public static boolean still(){return view!=null&&view.order.contains(near.actor())&&near.frozen();}
    public void onInitializeClient(){
        Die.prompt=n->{if(view!=null&&mc().currentScreen==null)mc().setScreen(new RollDialog(null,"throw","",n,"投擲實體骰","d"+n,null));};
        Guide.read=pages->mc().setScreen(new TutorialScreen(mc().currentScreen,pages));
        CardAlbum.open=hand->{
            if(mc().currentScreen==null){
                if(!ClientPlayNetworking.canSend(Host.Wire.ID)){send("?");return;}
                if(view==null)send("?");
                mc().setScreen(new AlbumScreen(hand));
            }
        };
        try{Options o=G.fromJson(Files.readString(settings()),Options.class);if(o!=null&&o.detail>=0&&o.detail<=2)prefs=o;}catch(Exception ignored){}
        Persona.clientName=Wardrobe::display;loadCards();CardArt.register();DiceTray.register();
        RoleCard.open=(hand,quick)->{
            if(mc().currentScreen!=null)return;
            cardHand=hand;quickBoard=quick;if(view==null)send("?");
        };
        open=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.startable.toggle",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.startable"));
        quickKey=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.startable.quick",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_B,"category.startable"));
        aimKey=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.startable.aim",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_G,"category.startable"));
        HudRenderCallback.EVENT.register((g,t)->{ZoneChat.hud(g);WorldMap.hud(g);if(Trail.active!=null)Trail.active.hud(g);else if(aim!=null)aim.hud(g);
            else if(view!=null&&view.order.contains(near.actor())&&view.get(view.turn)!=null&&mc().currentScreen==null){
                String line="第 "+view.round+" 輪 · "+view.get(view.turn).title()+" 行動    "+(near.frozen()?(near.canLift()?"可雙擊起飛":"移動暫停"):near.movement()+" 剩 "+near.left()+" 呎")+"    "+quickKey.getBoundKeyLocalizedText().getString()+" 動作";
                if(view.notice!=null)line=view.notice.responder().isEmpty()?"等待借機攻擊 · 暫停移動 約 "+ReactionDialog.seconds()+" 秒":"借機攻擊 · 按 "+quickKey.getBoundKeyLocalizedText().getString()+" 選擇武器或略過";
                if(near.pause()>0)line="等待 DM · "+near.pause()+" 秒    V → 我的角卡 可退出";
                int x=g.getScaledWindowWidth()/2;g.fill(x-135,5,x+135,22,0xcf241923);
                g.drawCenteredTextWithShadow(mc().textRenderer,mc().textRenderer.trimToWidth(line,262),x,10,Desk.gold);
            }});
        ClientPlayNetworking.registerGlobalReceiver(Host.Wire.ID,(w,c)->c.client().execute(()->receive(w.data())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->clear());
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            WorldMap.pulse();
            if(c.player!=null&&view==null&&++joined%60==8&&ClientPlayNetworking.canSend(Host.Wire.ID))send("?");
            CardArt.tick();
            if(c.player!=null){SaveDialog.show(false);ReactionDialog.show(false);}
            if(cardHand!=null&&view!=null&&c.player!=null&&c.currentScreen==null)openCard();
            if(waiting&&view!=null&&c.currentScreen==null){waiting=false;c.setScreen(new StartScreen());}
            if(Trail.active!=null&&(c.currentScreen!=null||!Trail.active.valid()))Trail.active=null;
            if(aim!=null&&(c.currentScreen!=null||!aim.active())){
                aim=null;if(c.currentScreen==null&&c.player!=null)tell("瞄準已取消，請重新確認棋局");
            }
            while(aimKey.wasPressed()&&c.player!=null&&c.currentScreen==null){
                if(Trail.active!=null)Trail.active.confirm(true);else if(aim!=null)aim.lock();
                else tell("請在角卡上點選物品、特性或法術");
            }
            while(quickKey.wasPressed()&&c.player!=null&&c.currentScreen==null){
                if(Trail.active!=null)Trail.active.confirm(false);else if(aim!=null)aim.adjust();else if(view!=null&&view.ask!=null)SaveDialog.show(true);else if(!ReactionDialog.show(true))QuickActions.open(null);
            }
            while(open.wasPressed()&&c.player!=null){
                if(Trail.active!=null){Trail.active=null;continue;}
                if(aim!=null){aim=null;continue;}
                if(view==null){waiting=ClientPlayNetworking.canSend(Host.Wire.ID);send("?");}
                else if(c.currentScreen==null){selected=view.playing.getOrDefault(view.me,selected);c.setScreen(new StartScreen());}
            }
            animate();
        });
        WorldRenderEvents.AFTER_ENTITIES.register(Client::draw);
    }
}
