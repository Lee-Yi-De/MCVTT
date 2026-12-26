package star;

import java.util.List;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import static star.CardAlbum.*;
import static star.Table.Cmd;

/** Real Minecraft ItemStacks and codec. No connected user or world is needed. */
public final class AlbumCheck {
    private static int passed;
    private static void require(boolean b,String what){
        if(!b)throw new AssertionError("album: "+what);
        passed++;
    }
    private static void reject(PlayerInventory inv,Cmd action,String why){
        try{move(inv,action);throw new AssertionError("accepted "+why);}
        catch(IllegalArgumentException expected){passed++;}
    }
    private static ItemStack card(String id){
        var s=new ItemStack(RoleCard.ITEM);RoleCard.link(s,id);return s;
    }
    private static int count(PlayerInventory inv){
        int n=0;
        for(int i=0;i<inv.size();i++){
            var s=inv.getStack(i);
            if(s.isOf(ITEM))n+=cards(s).size();
            if(s.isOf(RoleCard.ITEM))n++;
        }
        return n;
    }
    public static void run(){
        int off=PlayerInventory.OFF_HAND_SLOT;
        var inv=new PlayerInventory(null);
        ItemStack book=new ItemStack(ITEM);inv.setStack(0,book);
        ItemStack ink=new ItemStack(Items.INK_SAC),other=new ItemStack(ITEM);
        inv.setStack(2,ink);inv.setStack(3,other);
        reject(inv,request(inv,0,PUT,2),"non-card");
        reject(inv,request(inv,0,PUT,3),"nested album");
        var fake=card("a");fake.set(DataComponentTypes.CONTAINER,ContainerComponent.fromStacks(List.of(ink)));
        inv.setStack(4,fake);reject(inv,request(inv,0,PUT,4),"card with hidden container");
        require(inv.getStack(2)==ink&&inv.getStack(3)==other&&!hasCards(book),"failed moves are atomic");
        inv.removeStack(4);
        var hero=card("hero");
        int[] pix=new int[256];pix[2]=0xff12d6cc;
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA,hero,n->n.putString("startable_pixel",Artwork.encode(pix)));
        var original=hero.copy();inv.setStack(7,hero);
        Cmd put=request(inv,0,PUT,7);
        inv.selectedSlot=3;reject(inv,put,"switch hand slot before reply");inv.selectedSlot=0;
        inv.setStack(7,card("other"));reject(inv,put,"changed source");
        inv.setStack(7,hero);move(inv,put);
        require(inv.getStack(7).isEmpty()&&carries(inv,"hero")&&!carries(inv,"")&&contains(book,"hero"),"stored card is carried");
        reject(inv,put,"double click put");
        inv.setStack(9,card(""));inv.setStack(off,card("monster"));
        Cmd all=request(inv,0,ALL,0);inv.setStack(11,card("new"));reject(inv,all,"changed bulk selection");
        inv.removeStack(11);move(inv,request(inv,0,ALL,0));
        require(carries(inv,"")&&carries(inv,"monster")&&count(inv)==3&&cards(book).size()==3,"blank and offhand cards");
        require(inv.getStack(2)==ink&&inv.getStack(3)==other,"bulk leaves all other items");
        var registry=DynamicRegistryManager.of(Registries.REGISTRIES);
        var loaded=ItemStack.fromNbt(registry,book.encode(registry)).orElseThrow();
        require(ItemStack.areEqual(loaded,book)&&ItemStack.areEqual(cards(loaded).getFirst(),original),"world NBT preserves binding and painted art");
        inv.setStack(0,loaded);
        Cmd take=request(inv,0,TAKE,0);move(inv,take);
        require(ItemStack.areEqual(inv.getStack(1),original)&&count(inv)==3,"extract exact card");
        reject(inv,take,"double click take");
        for(int i=4;i<22;i++)inv.setStack(i,card("p"+i));
        int total=count(inv);move(inv,request(inv,0,ALL,0));
        require(cards(loaded).size()==16&&count(inv)==total&&loose(inv).size()==total-16,"partial bulk has no loss");
        reject(inv,request(inv,0,ALL,0),"full album");
        for(int i=0;i<36;i++)if(inv.getStack(i).isEmpty())inv.setStack(i,new ItemStack(Items.STONE));
        reject(inv,request(inv,0,TAKE,0),"full inventory");
        require(cards(loaded).size()==16&&count(inv)==total,"no spill when full");

        // Exercise the same extraction, vanilla drop pass, persistence and
        // hand-over used by the two lifecycle hooks, in isolation.
        var old=new PlayerInventory(null);old.setStack(0,loaded);old.setStack(23,new ItemStack(ITEM));
        old.setStack(off,new ItemStack(ITEM));old.setStack(2,card("loose"));old.setStack(4,ink);
        move(old,request(old,off,PUT,2));old.setStack(5,card("drop"));
        var kept=detach(old);
        require(kept.size()==3&&!carries(old,"loose")&&carries(old,"drop")&&old.getStack(4)==ink,"only albums protected from death drops");
        old.removeStack(4);old.removeStack(5);old.dropAll();restore(old,kept);
        require(carries(old,"loose")&&count(old)==17&&old.getStack(23).isOf(ITEM),"offhand and multiple albums survive");
        for(int i:List.of(0,23,off))old.setStack(i,ItemStack.fromNbt(registry,old.getStack(i).encode(registry)).orElseThrow());
        var respawned=new PlayerInventory(null);inherit(old,respawned);inherit(old,respawned);
        require(old.isEmpty()&&count(respawned)==17&&contains(respawned.getStack(off),"loose"),"saved books inherited exactly once");
        var cloned=new PlayerInventory(null);cloned.clone(respawned);inherit(respawned,cloned);
        require(count(cloned)==17&&cloned.getStack(1).isEmpty(),"keepInventory does not duplicate");
        var after=new PlayerInventory(null);after.setStack(0,ink);inherit(cloned,after);
        require(count(after)==17&&after.getStack(0)==ink&&after.getStack(1).isOf(ITEM),"occupied original slot uses free slot");
        System.out.println("QA album: "+passed+" checks passed");
    }
}
