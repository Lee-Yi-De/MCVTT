package star;

import net.minecraft.client.gui.widget.ButtonWidget;

/** Exercise the actual widget callbacks up to (but not including) the packet send. */
final class ProfessionCheck {
    private final ProfessionScreen screen;
    private final Table.Actor draft=Adventure.blank("寫角卡","alice");
    private int steps;
    private ProfessionCheck(int width,int height){
        screen=new ProfessionScreen(null,draft);
        screen.width=width;screen.height=height;screen.init();bounds();
    }
    private static void require(boolean pass,String reason){
        if(!pass)throw new AssertionError("Profession screen: "+reason);
    }
    private static String name(ButtonWidget button){return button.getMessage().getString();}
    private ButtonWidget get(String label){
        return screen.children().stream().map(ButtonWidget.class::cast)
            .filter(b->name(b).equals(label)).findFirst().orElseThrow(()->new AssertionError("Missing button "+label));
    }
    private void bounds(){
        var buttons=screen.children().stream().map(ButtonWidget.class::cast).toList();
        for(int i=0;i<buttons.size();i++){
            var a=buttons.get(i);
            int l=a.getX(),t=a.getY(),r=l+a.getWidth(),b=t+a.getHeight();
            require(l>=0&&t>=0&&r<=screen.width&&b<=screen.height,"off screen "+name(a));
            int width=name(a).codePoints().map(cp->cp<128?6:9).sum();
            require(width<=a.getWidth()-4,"label clipped "+name(a));
            for(int j=0;j<i;j++){
                var e=buttons.get(j);
                require(r<=e.getX()||b<=e.getY()||l>=e.getX()+e.getWidth()||t>=e.getY()+e.getHeight(),"overlap "+name(a)+" with "+name(e));
            }
        }
    }
    private void click(String label){
        var button=get(label);
        double x=button.getX()+button.getWidth()/2.,y=button.getY()+button.getHeight()/2.;
        require(button.visible&&button.active&&button.isMouseOver(x,y),"unreachable "+label);
        button.onClick(x,y);steps++;bounds();
    }
    private int exercise(){
        require(!get("＋ 兼職").active,"requires first class");
        click("選擇職業 ›");click("法師");click("1 級");click("3");
        click("3 級");click("20");
        require(!get("＋ 兼職").active&&!get("＋").active,"20 level limit");
        click("20 級");click("3");click("＋ 兼職");
        require(!get("法師").active,"forbid duplicate");
        click("戰士");click("1 級");click("2");
        click("＋ 兼職");click("牧師");click("＋ 兼職");click("魔契師");
        require(!get("自動法術位").active,"pact slots stay manual");
        click("‹ 上頁");click("下頁 ›");click("移除");
        click("自動法術位");click("dnd5e");click("dnd2024");
        click("法師 ›");screen.close();bounds();
        require(get("套用").active&&draft.level==0&&draft.profession.isEmpty(),"draft must stay local until sent");
        return steps;
    }
    static void run(){
        int clicks=new ProfessionCheck(320,240).exercise()+new ProfessionCheck(640,360).exercise();
        System.out.println("QA profession screen: "+clicks+" widget clicks at two GUI sizes, level limit, paging and draft isolation passed");
    }
}
