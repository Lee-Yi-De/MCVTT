package star;

// Pinned Plutonium v2.20.7 for Foundry 13. Metadata only. Regenerate via ranges.py.
final class Ranges {
    record Part(String label,int start,int length,String hash){
        int end(){return start+length-1;}
        String header(){return "bytes="+start+"-"+end();}
    }
    static final Part[] PARTS={
        new Part("法術",27669565,339230,"45eb808201e3af997d6e41d3e991e7af228cd4ec992df522755b118bb6410adc"),
        new Part("職業與子職",22972167,395548,"2420e5e5b04e1e79bac6e2d5d199e1f3ef5596bc3d277e492c371c06feeaa174"),
        new Part("種族",27288327,79117,"515964d2283069ffc3e0f2d7208e8d2389f2eb404815a11976e9c09dc050ba0e"),
        new Part("背景",12409406,149334,"3bb209c6754df3693edb2016fc845df4ddd296bff12e6f97c0b82ef97815c29a"),
        new Part("專長",24060148,64422,"921e4e307e638f43dfbcb77b653c9b614fea467853cc9fa383738a3280a83fa6"),
        new Part("物品與裝備",26486070,620480,"651752335051568b4be55d48ea6a42c90de68e37ec359deeb6ed0848f0445beb"),
        new Part("怪物",12587691,2204039,"cfc73ce6a38a2eadd926f0fe64eeb9557b4d9cc3a5c87c9a06b238048f1470e8"),
        new Part("可選特性",27243846,24985,"fc01c8fae0f91e35e6e846a9b2aff1f4d3d8c83936eb4534ebb0f05b0bf49a6b"),
        new Part("動作",84870,11249,"6bf373a247445aaa1550361b71746b1a333488cd0573dd6f145896ffc9b59fda"),
        new Part("獎勵",27530253,25866,"bd525f460565f32884c4694c43d1298f24eebb20df76d2a876c322a99f5c0d04"),
        new Part("角色選項",22953168,18999,"1b3f07ec40e235fd80d695413f22912eb72f6bc8ccefdacea3ae822cea8e74a2"),
        new Part("語言",27106550,9031,"fbaee34e170cb91289eca5d416e702e61af940b3a63e0a0868abac77031fcdd2"),
        new Part("靈能",27268831,19496,"203c1756bd8cf67e237ec98c4b911def382e9d0c87f6912016fd59e24c1532a2")
    };
}
