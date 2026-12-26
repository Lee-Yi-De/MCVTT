package star;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.*;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.world.World;
import static star.Table.*;

/** A physical, tradeable card collection. The server moves existing stacks,
 * never materializes items from a client-provided stack or actor id. */
public final class CardAlbum extends Item {
    static final CardAlbum ITEM=new CardAlbum();
    static final int LIMIT=16, PUT=1, TAKE=2, ALL=3;
    static Consumer<Hand> open=h->{};
    private CardAlbum(){super(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));}
    @Override public boolean canBeNested(){return false;}
    static void register(){
        Registry.register(Registries.ITEM,Identifier.of("startable","card_album"),ITEM);
        UseBlockCallback.EVENT.register((p,w,h,hit)->interact(p,h));
        UseEntityCallback.EVENT.register((p,w,h,e,hit)->interact(p,h));
        ServerPlayerEvents.COPY_FROM.register((old,next,alive)->{
            if(!alive)inherit(old.getInventory(),next.getInventory());
        });
    }
    static ActionResult interact(PlayerEntity p,Hand hand){
        if(p.isSpectator()||!p.getStackInHand(hand).isOf(ITEM))return ActionResult.PASS;
        if(p.getWorld().isClient)open.accept(hand);
        return ActionResult.SUCCESS;
    }
    @Override public TypedActionResult<ItemStack> use(World w,PlayerEntity p,Hand hand){
        interact(p,hand);
        return TypedActionResult.success(p.getStackInHand(hand),w.isClient);
    }
    @Override public void appendTooltip(ItemStack stack,TooltipContext ctx,List<Text> lines,TooltipType t){
        lines.add(Text.literal("右鍵收取角卡或扮演  ·  "+cards(stack).size()+" / "+LIMIT).formatted(Formatting.GOLD));
        lines.add(Text.literal("隨身攜帶時，死亡保留冊子和冊內角卡").formatted(Formatting.GREEN));
        lines.add(Text.literal("只收角卡 · 散卡仍會掉落").formatted(Formatting.GRAY));
    }
    private static ContainerComponent content(ItemStack book){
        return book.getOrDefault(DataComponentTypes.CONTAINER,ContainerComponent.DEFAULT);
    }
    static List<ItemStack> cards(ItemStack book){
        return book.isOf(ITEM)?content(book).streamNonEmpty().toList():List.of();
    }
    static boolean hasCards(ItemStack stack){
        return stack.isOf(ITEM)&&content(stack).iterateNonEmpty().iterator().hasNext();
    }
    static boolean contains(ItemStack book,String id){
        if(!book.isOf(ITEM))return false;
        for(ItemStack s:content(book).iterateNonEmpty())
            if(s.isOf(RoleCard.ITEM)&&id.equals(RoleCard.link(s)))return true;
        return false;
    }
    static boolean carries(PlayerInventory inv,String id){
        return inv.contains(s->s.isOf(RoleCard.ITEM)?id.equals(RoleCard.link(s)):contains(s,id));
    }
    static boolean valid(ItemStack s){
        return s.isOf(RoleCard.ITEM)&&s.getCount()==1&&!s.contains(DataComponentTypes.CONTAINER)
            &&!s.contains(DataComponentTypes.BUNDLE_CONTENTS);
    }
    static boolean packSlot(int slot){
        return slot>=0&&slot<PlayerInventory.MAIN_SIZE||slot==PlayerInventory.OFF_HAND_SLOT;
    }
    static List<Integer> loose(PlayerInventory inv){
        var result=new ArrayList<Integer>();
        for(int i=0;i<inv.size();i++)if(packSlot(i)&&valid(inv.getStack(i)))result.add(i);
        return result;
    }
    static String stamp(List<ItemStack> items){
        var out=new StringBuilder();
        for(var item:items)out.append(RoleCard.stamp(item));
        return Artwork.digest(out.toString().getBytes(StandardCharsets.UTF_8));
    }
    static Cmd request(PlayerInventory inv,int slot,int mode,int index){
        var inside=cards(inv.getStack(slot));
        String expected=switch(mode){
            case PUT -> RoleCard.stamp(inv.getStack(index));
            case TAKE -> RoleCard.stamp(inside.get(index));
            case ALL -> stamp(loose(inv).stream().map(inv::getStack).toList());
            default -> throw new IllegalArgumentException("請重新選擇操作");
        };
        return new Cmd("album",0,"",slot,0,index,mode,stamp(inside),expected);
    }
    static String move(PlayerInventory inv,Cmd q){
        int slot=q.x(),i=q.index();
        check(slot==inv.selectedSlot||slot==PlayerInventory.OFF_HAND_SLOT,"請重新手持角卡冊");
        ItemStack book=inv.getStack(slot);
        check(book.isOf(ITEM)&&book.getCount()==1,"請手持角卡冊");
        var list=new ArrayList<>(cards(book));
        check(list.size()<=LIMIT&&list.stream().allMatch(CardAlbum::valid),"冊內有異常物品，已停止操作");
        check(stamp(list).equals(q.text()),"冊內角卡已變動，請重新選擇");
        if(q.mode()==TAKE){
            check(i>=0&&i<list.size()&&RoleCard.stamp(list.get(i)).equals(q.arg()),"請重新選擇要取出的卡");
            int dest=inv.getEmptySlot();
            check(dest>=0,"背包已滿，角卡仍在冊內。請先空出一格");
            ItemStack taken=list.remove(i);
            write(book,list);inv.setStack(dest,taken);
            return dest<9?"已取出至快捷列第 "+(dest+1)+" 格":"已取出至背包";
        }
        check(q.mode()==ALL||q.mode()==PUT,"請重新選擇操作");
        check(list.size()<LIMIT,"角卡冊已滿，請取出一張再收卡");
        List<Integer> source;
        if(q.mode()==ALL){
            source=loose(inv);
            check(!source.isEmpty(),"背包裡沒有可收的角卡");
            check(stamp(source.stream().map(inv::getStack).toList()).equals(q.arg()),"背包角卡已變動，請重新選擇");
        }else{
            check(packSlot(i)&&valid(inv.getStack(i)),"只能收進單張實體角卡");
            check(RoleCard.stamp(inv.getStack(i)).equals(q.arg()),"這張角卡已變動，請重新選擇");
            source=List.of(i);
        }
        int count=Math.min(LIMIT-list.size(),source.size());
        for(int k=0;k<count;k++)list.add(inv.getStack(source.get(k)).copy());
        write(book,list);
        for(int k=0;k<count;k++)inv.removeStack(source.get(k));
        return "已收好 "+count+" 張"+(count<source.size()?"，冊子已滿，其餘仍在背包":"，隨身死亡保留");
    }
    static void write(ItemStack book,List<ItemStack> list){
        if(list.isEmpty())book.remove(DataComponentTypes.CONTAINER);
        else book.set(DataComponentTypes.CONTAINER,ContainerComponent.fromStacks(list));
    }
    static void handle(ServerPlayerEntity p,Cmd q){
        check(p.isAlive()&&!p.isSpectator()&&p.currentScreenHandler==p.playerScreenHandler,"請回到世界手持角卡冊再操作");
        String msg=move(p.getInventory(),q);
        p.getInventory().markDirty();p.playerScreenHandler.sendContentUpdates();
        Host.send(p,"M"+msg);
    }
    // Keep albums on the dying player's inventory, so a save/disconnect before
    // respawn needs no in-memory account cache or additional world data.
    public static Map<Integer,ItemStack> detach(PlayerInventory inv){
        Map<Integer,ItemStack> books=new LinkedHashMap<>();
        for(int i=0;i<inv.size();i++)if(packSlot(i)&&inv.getStack(i).isOf(ITEM))books.put(i,inv.removeStack(i));
        return books;
    }
    public static void restore(PlayerInventory inv,Map<Integer,ItemStack> books){
        for(var e:books.entrySet()){
            int dest=inv.getStack(e.getKey()).isEmpty()?e.getKey():inv.getEmptySlot();
            if(dest>=0)inv.setStack(dest,e.getValue());
        }
    }
    static void inherit(PlayerInventory old,PlayerInventory next){
        for(int i=0;i<old.size();i++){
            var book=old.getStack(i);
            if(!packSlot(i)||!book.isOf(ITEM))continue;
            // Vanilla already copied it when keepInventory is on.
            if(ItemStack.areEqual(book,next.getStack(i)))continue;
            int dest=next.getStack(i).isEmpty()?i:next.getEmptySlot();
            if(dest>=0)next.setStack(dest,old.removeStack(i));
        }
    }
}
