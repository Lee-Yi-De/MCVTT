package star;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.util.*;
import net.minecraft.world.World;
import java.util.function.Consumer;
import java.util.List;

final class Guide extends Item {
    static Consumer<List<String>> read=pages->{};
    final List<String> pages;
    Guide(List<String> pages){super(new Item.Settings().maxCount(1));this.pages=pages;}
    static final List<String> recipes=List.of(
        "§l合成｜隨身物品§r\n\n紙＋墨囊＝空白角卡\n角卡＋紙＝同步副本，原卡保留。\n\n書＋紙＝玩家手冊\n書＋墨囊＝DM 手冊\n\n全為無序合成。怪物卡從圖鑑取得。",
        "§l合成｜實體骰§r\n\n每種都用一顆石英，加下列一份染料。\n\nd4　綠色\nd6　藍色\nd8　橙色\nd10　紫色\nd12　粉紅色\nd20　黃色\nd100　白色\n右鍵選加值與優劣勢。");
    static List<String> book(String... chapters){
        var result=new java.util.ArrayList<>(List.of(chapters));result.addAll(recipes);return List.copyOf(result);
    }
    static final Guide PLAYER=new Guide(book(
        "§lMCVTT 玩家手冊§r\n\n§l01｜第一次開卡§r\n手持角卡按右鍵，輸入角色名，按建立空白卡。\n\n不需書庫。按編輯，點原數值後按 Enter 儲存，Esc 取消。先填生命上限與步速。",
        "§l我的角色與 DM§r\n\n按 V → 我的角色與 DM，切換背包裡的角色。每人最多八名 PC。\n\n點 DM 與封鎖，自行選擇主持人。可拒絕邀請、撤回或封鎖。",
        "§l02｜在世界生活§r\n\n按扮演角色，把角卡留在背包。照常採集、建造、走路。\n\n飛速填 30 代表 30 呎。雙擊跳躍起飛，按住跳躍上升，潛行下降。結束扮演前請降落。",
        "§l03｜開口與擲骰§r\n\nT 開原版聊天。點旁邊的頻道切換，或用 /ic 場內、/ooc 場外。\n\n點技能後，可填 1d4-2 再選優勢、普通或劣勢。/r 2d6+3 直接骰。",
        "§lE 小地圖 · T 聊天§r\n\nT → RP 空間。標記第一角，到對角區塊再開 RP 空間，輸入名稱並建立。單區塊可填名稱按「單格建立」。\n\n點場內或場外切換。區內所有人都可加入。按一般回到原頻道。",
        "§lRP 空間骰與戰報§r\n\nRP 空間場內與場外各自收公開骰。/r 1d20+5 可試擲。實體骰也跟隨RP 空間。\n\n私骰與戰鬥照原權限處理。按 T → RP 空間 → 戰報查紀錄。",
        "§l多團同場§r\n\nV 選擇 DM，各團分別骰先攻。DM 按開始本團先攻。輪數、戰報和待骰豁免按 DM 分開。\n\n進入RP 空間只開放聊天，不會參戰。",
        "§l近戰觸及§r\n\n自訂單體攻擊時點「攻擊 · 自動」可切近戰或遠程。距離填格數，1 格 5 呎。\n\n長矛等長觸及武器可指定近戰。短射程投射物可指定遠程，避免觸發反應。",
        "§l撤離與借機攻擊§r\n\n移動前按 B → 撤離，可花動作免於借機攻擊。\n\nDM 手冊底部可開借機攻擊提示。彈窗選武器或略過，B 可重開，約 12 秒自動放行。關閉提示時，先停步再按 B 手動反擊。",
        "§l等待 DM§r\n\n原 DM 帶手冊回來可續戰。保留約 90 秒。\n\n不想等時，按 V → 我的角色與 DM → 我的角卡，按兩次退出先攻。仍保留原授權。",
        "§l04｜增加內容§r\n\n物品、特性或法術頁按＋手寫。要查書時才按 5etools。\n\n治療自己可選治療、自身、骰式 1d8+2。有限次數請填環位及次數，例如 0 3。",
        "§l05｜戰鬥§r\n\nV 選角色骰先攻。開始後，輪到你才移動。1 格算 5 呎。\n\n點角卡動作，瞄準地面或生物。G 確認、V 取消。蹲下選自己。也可按 B 微調。",
        "§l06｜隨身動作§r\n\n平時按 B，收藏的動作排在最前面。可直接骰先攻。\n\n自己的回合可消耗動作疾走、閃避或撤離。結束回合需按兩次確認。",
        "§l07｜調整落點§r\n\n瞄準時按 B 固定落點。上下、東西、南北移動一格。可翻頁查看目標。\n\n單體指定一人。範圍包含所有列出的角色，請留意隊友。"));
    static final Guide DM=new Guide(book(
        "§lMCVTT DM 手冊§r\n\n§l01｜世界就是場景§r\n玩家用本尊走動。請在遊戲中選好地點。平時沒有移動限制。\n\n任何人攜帶 DM 手冊都能主持。玩家在 V 選擇 DM，隨時可撤回或封鎖。",
        "§l主持流程§r\n\n手冊右鍵 → 邀請玩家。玩家在 V → 我的角色與 DM 同意。\n\n手冊點自己的怪物，按移動，瞄準地面後 G 確認。攻擊直接點技能。",
        "§l02｜準備怪物§r\n\n手冊右鍵 → 怪物圖鑑。可先領霧牙狼或燼燈骷髏試玩。搜尋 MM 或 XMM 時請使用有權使用的書庫。\n\n預覽 NPC，領怪物卡。手持卡，對方塊 Shift＋右鍵召喚。",
        "§l怪物外觀§r\n\n手冊 → 我的怪物 → Skin。可輪選人形外觀或拖入 64×64 PNG，按儲存套用。\n\n按自動外觀再儲存可恢復預設造型。自訂 Skin 不改變原怪物種類。",
        "§l03｜控制 NPC§r\n\n參戰後用手冊右鍵點怪物，選移動。戰鬥外可用原卡重新放置。\n\n瞄準地面自動繞路。B 加轉角，潛行＋B 撤回，G 出發，V 取消。行進中用手冊點牠停步。",
        "§l移動與飛行§r\n\n可踏上或走下一格。地面需有完整頂面。紅色為超出速度，潛行＋G 走到可達處。\n\n有飛速的怪物，按住 Shift 點移動可飛行。飛行沿直線走，請用轉角避開牆壁。",
        "§l04｜開始遭遇§r\n\nV 逐一選取 NPC 骰先攻。請參戰玩家也各自骰。核對後按開始本團先攻。\n\n漏掉的角色可以加入先攻。旁觀者照常移動。",
        "§l多團同場§r\n\nV 選擇 DM，各團分別骰先攻。DM 按開始本團先攻。輪數、戰報和待骰豁免按 DM 分開。\n\n進入RP 空間只開放聊天，不會參戰。",
        "§l近戰觸及§r\n\n自訂單體攻擊時點「攻擊 · 自動」可切近戰或遠程。距離填格數，1 格 5 呎。\n\n長矛等長觸及武器可指定近戰。短射程投射物可指定遠程，避免觸發反應。",
        "§l撤離與借機攻擊§r\n\n移動前按 B → 撤離，可花動作免於借機攻擊。\n\nDM 手冊底部可開借機攻擊提示。彈窗選武器或略過，B 可重開，約 12 秒自動放行。關閉提示時，先停步再按 B 手動反擊。",
        "§l暫時斷線§r\n\n先攻保留 90 秒。以原帳號返回，恢復非旁觀狀態且攜帶手冊，可接續回合與待裁定豁免。\n\n玩家可自行退出，逾時解除先攻。",
        "§l05｜裁定§r\n\n查看 V 主持頁。等候中可代擲、取消或調整傷害。專注另擲。敘事效果須手動裁定。\n\n卡片生命值與生存血量分開。戰鬥結束請按結束本團戰鬥。",
        "§l06｜限時狀態§r\n\n編輯項目可選附加中毒、失明或受束縛。目標結束回合時扣一次。專注中斷會解除連動效果。\n\nB 快速切到當前怪物。V 可手選角色。"));
    static void register(){
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player,world,hand,entity,hit)->{
            if(!player.getStackInHand(hand).isOf(DM)||player.isSpectator())return ActionResult.PASS;
            if(player instanceof net.minecraft.server.network.ServerPlayerEntity sp)Host.manual(sp,entity);
            return ActionResult.SUCCESS;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,world,hand,hit)->{
            if(!player.getStackInHand(hand).isOf(DM)||player.isSpectator())return ActionResult.PASS;
            if(player instanceof net.minecraft.server.network.ServerPlayerEntity sp)Host.manual(sp,null);
            return ActionResult.SUCCESS;
        });
        Registry.register(Registries.ITEM,Identifier.of("startable","player_guide"),PLAYER);
        Registry.register(Registries.ITEM,Identifier.of("startable","dm_guide"),DM);
    }
    public TypedActionResult<ItemStack> use(World w,PlayerEntity p,Hand h){
        if(this==DM){if(p instanceof net.minecraft.server.network.ServerPlayerEntity sp)Host.manual(sp,null);}
        else if(w.isClient)read.accept(pages);
        return TypedActionResult.success(p.getStackInHand(h),w.isClient);
    }
}
