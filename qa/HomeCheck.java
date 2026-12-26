package star;

import java.util.List;
import java.util.Map;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import static star.StartScreen.Task;

/** Runs the V page's decision logic against Minecraft inventories without rendering a screen. */
public final class HomeCheck {
    private final PlayerInventory bag=new PlayerInventory(null);
    private final Table.View v=new Table.View();
    private int checks;
    private void expect(Task task,int slot,String actor){
        var step=StartScreen.suggestion(v,bag);
        if(step.task()!=task||step.slot()!=slot||!step.actor().equals(actor))
            throw new AssertionError("Home expected "+task+" at slot "+slot+", got "+step);
        checks++;
    }
    public static void run(){new HomeCheck().exercise();ProfessionCheck.run();}
    private void exercise(){
        v.me="owner";v.terrain=new Terrain();v.turn="";v.order=List.of();
        var other=Adventure.blank("Other","someone");
        v.actors=List.of(other);
        expect(Task.ISSUE,-1,"");
        for(int i=0;i<PlayerInventory.MAIN_SIZE;i++)bag.setStack(i,new ItemStack(Items.STONE));
        expect(Task.PACK,-1,"");
        bag.clear();
        ItemStack blank=new ItemStack(RoleCard.ITEM);
        bag.setStack(24,blank);
        expect(Task.PACK,-1,"");
        bag.setStack(5,blank.copy());
        expect(Task.WRITE,5,"");
        bag.setStack(PlayerInventory.OFF_HAND_SLOT,blank.copy());
        expect(Task.WRITE,PlayerInventory.OFF_HAND_SLOT,"");
        if(bag.selectedSlot!=0||bag.getStack(24)!=blank)throw new AssertionError("Suggestion moved items");
        bag.clear();
        ItemStack album=new ItemStack(CardAlbum.ITEM);
        CardAlbum.write(album,List.of(blank));
        bag.setStack(24,album);
        expect(Task.PACK,-1,"");
        bag.setStack(2,bag.removeStack(24));
        expect(Task.ALBUM,2,"");
        var mine=Adventure.blank("A",v.me);
        v.actors=List.of(other,mine);
        expect(Task.CHOOSE,-1,"");
        ItemStack bound=new ItemStack(RoleCard.ITEM);RoleCard.link(bound,mine.id);
        CardAlbum.write(album,List.of(bound));
        expect(Task.PLAY,-1,mine.id);
        v.actors=List.of(other,mine,Adventure.blank("B",v.me));
        expect(Task.CHOOSE,-1,"");
        v.playing=Map.of(v.me,mine.id);
        expect(Task.ACTIONS,-1,mine.id);
        var monster=Catalog.npc("Wolf");v.gm=true;v.actors=List.of(mine,monster);v.turn=monster.id;
        v.order=List.of(monster.id,mine.id);
        expect(Task.ACTIONS,-1,monster.id);
        v.pending=new Table.Pending();
        expect(Task.REVIEW,-1,v.pending.token);
        v.pending=null;
        v.notice=new Opportunity.Notice("reaction",monster.id,mine.id,new Adventure.Spot("world",0,0,0),List.of(0),200);
        expect(Task.REACT,-1,"reaction");
        v.notice=null;
        v.ask=new Table.SaveAsk("save",mine.id,mine.name,"Test",1,12,0,false,0,false,false);
        expect(Task.SAVE,-1,"save");
        System.out.println("QA "+checks+" V home suggestions with Minecraft inventory passed");
    }
}
