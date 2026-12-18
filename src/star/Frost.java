package star;
import java.util.*;
import static star.Table.*;
import static star.Catalog.*;

/** A self-contained encounter. No world blocks or external assets are changed. */
final class Frost {
    static void start(Table t,String owner){
        check(t.actors.isEmpty()&&t.terrain.walls().isEmpty()&&t.terrain.clouds().isEmpty(),"短團需要沒有棋子、牆或迷霧的空桌");
        check(t.journal.pages.size()<=36&&t.journal.pages.stream().noneMatch(p->p.title().equals("霜燈渡口 · 末班船")),"手札已存在或空間不足");
        // Two broken parapets and a boathouse. Leave the central sightline open.
        for(int z:new int[]{-3,3})t.terrain.paint(0,-2,z,2,z);
        t.terrain.paint(0,4,-5,8,-5);t.terrain.paint(0,8,-5,8,1);
        t.terrain.paint(0,4,-5,4,-3);t.terrain.paint(0,4,1,8,1);
        t.terrain.paint(2,4,-5,8,1);
        List<Action> book=basics();
        pc(t,owner,"芮恩 · 燈術師",-4,0,26,13,new int[]{0,2,2,4,1,1},4,book.get(1),book.get(0),book.get(2));
        pc(t,owner,"黎芽 · 司祭",-4,2,31,15,new int[]{1,1,2,0,4,2},11,book.get(6),book.get(4),act("晨光",0,0,12,1,"2d8",5,0,-1));
        pc(t,owner,"卡爾 · 護衛",-2,0,42,17,new int[]{4,1,3,0,1,0},0,act("破冰錘",0,0,1,1,"2d6+4",12,0,-1),act("重整呼吸",3,5,0,1,"1d10+5",0,0,1));
        pc(t,owner,"琉 · 尋跡者",-3,-2,33,15,new int[]{1,4,2,1,3,0},12,act("銀羽",0,0,24,1,"2d8+4",11,0,-1),act("雪地追蹤",5,5,0,1,"1d4",0,0,-1));
        pc(t,owner,"奧爾 · 歌者",-5,-1,29,14,new int[]{0,2,1,2,1,4},17,act("回音",2,0,12,1,"3d6",7,0,-1),act("安魂曲",3,1,10,2,"1d6+4",5,1,-1));
        Actor ferryman=npc("渡夫 · 桑");ferryman.team=0;t.add(ferryman,0,1);
        for(int i=0;i<3;i++){
            Actor w=npc("霜鈴 "+(i+1));w.hp=w.max=27;w.immune.add("寒冷");
            w.actions=new ArrayList<>(List.of(act("冰鳴",0,0,6,1,"2d6+2",2,0,-1)));
            if(i==1)w.res.add("火焰");
            t.add(w,2+i%2,i-1);
        }
        Actor lost=npc("學徒 · 彌爾");lost.team=0;lost.hidden=true;lost.hp=4;
        t.add(lost,6,-2);lost.hidden=false; // Visibility now follows the fog.
        page(t,"霜燈渡口 · 末班船","冰河底下傳來三聲鈴響。一艘空船逆流靠岸，纜繩上還掛著熱騰騰的茶壺。渡夫用手套捂住船鈴。「別讓它響第四聲。上一次，整座船屋都沉到冰下去了。」",
            "真相：船屋被凍進上一刻，霜鈴是三段求救回音。先讓大家查渡口，再逐張公開其他手札。別急著擲先攻，交涉也能救人。",true);
        page(t,"01 · 雪地腳印","腳印只到船頭。每一個腳印裡，都有三圈向外擴散的漣漪。第三圈剛散，船屋裡就有人敲窗。",
            "團骰察覺 DC 12，成功者聽出敲窗與鈴聲相隔一拍。全失敗仍給腳印，渡夫緊張拉繩，危機提前一拍。",false);
        page(t,"02 · 壺底的刻字","「一聲離岸，兩聲返航。三聲求救，請以靜默的一拍作答。」茶壺底下還有一行歪歪扭扭的小字。「師父，這次換我等你。」",
            "調查茶壺就給。安撫渡夫或隔開鈴舌、靜待一拍即解。強敲第四聲或攻擊會開戰。霜鈴可被安撫，停止敲擊一輪也能結束。",false);
        page(t,"03 · 解凍的船屋","最後一聲鈴響消散。冰面上，倒影先一步推開了船屋的門。裡頭有人舉著一盞快熄的燈。「茶還熱嗎？」",
            "結束戰鬥，場景 → 牆與迷霧，清除右上方霧區。學徒剩 4 HP。請玩家決定由誰接過霜燈。若三枚霜鈴都完好，燈能保留一次已說出口的告別。",false);
        t.info("霜燈渡口｜請開啟手札閱讀末班船。");
        t.gmInfo("五位預製角色可在主持頁交給玩家。先讀手札中的主持筆記。");
    }
    static void pc(Table t,String owner,String name,int x,int z,int hp,int ac,int[] mod,int skill,Action... moves){
        Actor a=new Actor();a.owner=owner;a.name=name;a.hp=a.max=hp;a.ac=ac;a.mod=mod;a.saves=mod.clone();
        for(int i=0;i<18;i++)a.skills[i]=mod[ATTR[i]]+(i==skill?3:0);
        if(skill==0||skill==12)Arrays.fill(a.cap,0);
        if(skill==0||skill==11)moves[skill==0?1:0].cost=1;
        if(skill==12)moves[1].note="請主持人給予附近的一條足跡線索。";
        if(skill==17)moves[0].save=4;
        a.actions.addAll(Arrays.asList(moves));a.actions.add(basics().get(5));t.add(a,x,z);
    }
    static void page(Table t,String title,String text,String secret,boolean shared){
        t.journal.pages.add(new Journal.Page(id(),title,text,secret,shared));
    }
}
