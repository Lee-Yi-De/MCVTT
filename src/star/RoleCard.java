package star;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.recipe.*;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.world.World;
import java.util.*;
import java.util.function.Function;
import static star.Table.*;

/** The only MCVTT component on a card is an opaque actor key.
 * Display names are resolved against the holder's current, filtered view. */
final class RoleCard extends Item {
    static final RoleCard ITEM=new RoleCard();
    static final String KEY="startable_actor";
    static final RecipeSerializer<Copy> COPY=new SpecialRecipeSerializer<>(Copy::new);
    static Function<String,String> visibleName=k->"";
    static final Map<UUID,Long> claimed=new HashMap<>();
    RoleCard(){super(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));}
    static void register(){
        Registry.register(Registries.ITEM,Identifier.of("startable","character_card"),ITEM);
        Registry.register(Registries.RECIPE_SERIALIZER,Identifier.of("startable","copy_card"),COPY);
        UseBlockCallback.EVENT.register((player,world,hand,hit)->interact(player,hand));
        UseEntityCallback.EVENT.register((player,world,hand,entity,hit)->interact(player,hand));
    }
    static ActionResult interact(PlayerEntity p,Hand hand){
        if(p.isSpectator()||!p.getStackInHand(hand).isOf(ITEM))return ActionResult.PASS;
        // The client opens the screen. The server consumes the interaction so a
        // door, chest, villager, etc. does not intercept it.
        if(p.getWorld().isClient)open.accept(hand,p.isSneaking());
        return ActionResult.SUCCESS;
    }
    static java.util.function.BiConsumer<Hand,Boolean> open=(hand,fast)->{};
    @Override public TypedActionResult<ItemStack> use(World world,PlayerEntity player,Hand hand){
        interact(player,hand);return TypedActionResult.success(player.getStackInHand(hand),world.isClient);
    }
    static String art(ItemStack stack){
        var c=stack.get(DataComponentTypes.CUSTOM_DATA);
        return c==null?"":c.copyNbt().getString("startable_pixel");
    }
    static String stamp(ItemStack stack){return Artwork.digest((link(stack)+"|"+art(stack)).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    static String link(ItemStack stack){
        if(!stack.isOf(ITEM))return "";
        NbtComponent c=stack.get(DataComponentTypes.CUSTOM_DATA);
        return c==null?"":c.copyNbt().getString(KEY);
    }
    static void link(ItemStack stack,String id){
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA,stack,n->{if(id.isEmpty())n.remove(KEY);else n.putString(KEY,id);});
    }
    @Override public Text getName(ItemStack stack){
        String k=link(stack),name=k.isEmpty()?"":visibleName.apply(k);
        return name.isEmpty()?super.getName(stack):Text.literal("角色卡 · "+name);
    }
    @Override public void appendTooltip(ItemStack stack,Item.TooltipContext ctx,List<Text> lines,TooltipType t){
        String k=link(stack);
        lines.add(Text.literal(k.isEmpty()?"空白 · 可綁定自己的角色":visibleName.apply(k).isEmpty()?"已綁定 · 目前不可見":"已綁定 · 副本同步更新").formatted(Formatting.AQUA));
        lines.add(Text.literal("右鍵 開卡   怪物卡 Shift＋右鍵 召喚").formatted(Formatting.GOLD));
        lines.add(Text.literal("加一張紙合成副本，原卡保留").formatted(Formatting.GRAY));
        lines.add(Text.literal("收進角卡冊可防死亡掉落 · 書＋皮革").formatted(Formatting.GREEN));
    }
    static void issue(ServerPlayerEntity p,Table t,boolean automatic,String actor){
        String uid=p.getUuidAsString();
        if(automatic&&t.cardRecipients.contains(uid))return;
        var inv=p.getInventory();
        for(int i=0;i<inv.size();i++){
            ItemStack stack=inv.getStack(i);
            boolean stored=automatic?CardAlbum.hasCards(stack):CardAlbum.contains(stack,actor);
            if(stored||stack.isOf(ITEM)&&(automatic||link(stack).equals(actor))){
                if(t.cardRecipients.add(uid))Host.dirty=true;
                if(!automatic)Host.send(p,stored?"E這張卡已在角卡冊裡，手持冊子按右鍵查看":"E已有相同的卡 · 請查看背包或副手");
                return;
            }
        }
        if(!automatic&&!Host.gm(p)&&System.nanoTime()-claimed.getOrDefault(p.getUuid(),System.nanoTime()-11000000000L)<10000000000L){
            Host.send(p,"E補領間隔為 10 秒");return;
        }
        int slot=inv.getEmptySlot();
        if(slot<0){Host.send(p,"E背包已滿。清出空格後到MCVTT → 角色補領");return;}
        ItemStack result=new ItemStack(ITEM);if(!actor.isEmpty())link(result,actor);inv.setStack(slot,result);inv.markDirty();p.currentScreenHandler.sendContentUpdates();
        t.cardRecipients.add(uid);Host.dirty=true;
        if(!automatic)claimed.put(p.getUuid(),System.nanoTime());
        Host.send(p,"E已放入角色卡 · 背包第 "+(slot+1)+" 格，手持右鍵開啟");
    }
    static ItemStack held(ServerPlayerEntity p,int index){
        check(index==0||index==1,"請重新選擇手牌");
        var stack=p.getStackInHand(index==0?Hand.MAIN_HAND:Hand.OFF_HAND);
        check(stack.isOf(ITEM),"請先把角色卡拿在手上");return stack;
    }
    static void write(ServerPlayerEntity p,ItemStack stack,String id){
        link(stack,id);p.getInventory().markDirty();p.currentScreenHandler.sendContentUpdates();
    }
    static boolean manage(ServerPlayerEntity p,Table t,User u,Cmd q){
        if("cardIssue".equals(q.op())){issue(p,t,false,"");return true;}
        if("cardPrint".equals(q.op())){
            check(q.rev()==t.rev,"戰局已變更，請再確認");
            issue(p,t,false,t.bindable(u,q.actor()));return true;
        }
        if("paintItem".equals(q.op())){
            var held=held(p,q.index());
            check(stamp(held).equals(q.arg()),"手牌已改變，請重新開啟畫板");
            String icon=q.text();
            if(!icon.isEmpty())check(Arrays.stream(Artwork.decode(icon)).anyMatch(c->c!=0),"圖案不能完全透明");
            NbtComponent.set(DataComponentTypes.CUSTOM_DATA,held,n->{if(icon.isEmpty())n.remove("startable_pixel");else n.putString("startable_pixel",icon);});
            p.getInventory().markDirty();p.currentScreenHandler.sendContentUpdates();
            Host.send(p,"E已更新手上這張卡的物品外觀");return true;
        }
        if(!Set.of("cardLink","cardClear").contains(q.op()))return false;
        var card=held(p,q.index());
        check(t.rev==q.rev()&&link(card).equals(q.arg()),"手牌或棋局已變更，請再確認");
        String id=q.op().equals("cardClear")?"":t.bindable(u,q.actor());
        write(p,card,id);Host.send(p,id.isEmpty()?"E手上這張卡已解除綁定":"E已綁定 "+t.actors.get(id).name+"，副本將同步更新");return true;
    }
    static final class Copy extends SpecialCraftingRecipe {
        Copy(CraftingRecipeCategory cat){super(cat);}
        private static int source(CraftingRecipeInput in){
            int card=-1;boolean paper=false;
            for(int i=0;i<in.getSize();i++){
                var s=in.getStackInSlot(i);if(s.isEmpty())continue;
                if(card<0&&s.isOf(ITEM))card=i;
                else if(!paper&&s.isOf(Items.PAPER))paper=true;
                else return -1;
            }
            return paper?card:-1;
        }
        public boolean matches(CraftingRecipeInput in,World world){return source(in)>=0;}
        public ItemStack craft(CraftingRecipeInput in,RegistryWrapper.WrapperLookup reg){
            int i=source(in);return i<0?ItemStack.EMPTY:in.getStackInSlot(i).copyWithCount(1);
        }
        public DefaultedList<ItemStack> getRemainder(CraftingRecipeInput in){
            var out=DefaultedList.ofSize(in.getSize(),ItemStack.EMPTY);int i=source(in);
            if(i>=0)out.set(i,in.getStackInSlot(i).copyWithCount(1));return out;
        }
        public boolean fits(int width,int height){return width*height>=2;}
        public RecipeSerializer<?> getSerializer(){return COPY;}
    }
}
