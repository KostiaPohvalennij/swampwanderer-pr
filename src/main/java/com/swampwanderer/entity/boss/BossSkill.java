package com.swampwanderer.entity.boss;

public enum BossSkill {
    CLAW_SWIPE("attack_claw_swipe", "attack_claw_swipe_left", 32, 15, 1.0f, false, 0, 0, 0),
    TWIN_COMBO_1("twin_combo_1", null, 11, 6, 1.70f, false, 0, 0, 0),
    TWIN_COMBO_2("twin_combo_2", null, 11, 6, 1.70f, false, 0, 0, 0),
    TWIN_COMBO_3("twin_combo_3", null, 13, 5, 1.50f, false, 0, 0, 0),
    TWIN_COMBO_4("twin_combo_4", null, 15, 9, 1.36f, false, 0, 0, 0),
    AOE_SWEEP("attack_aoe_sweep", null, 32, 14, 1.0f, true, 160, 160, 14),
    PETAL_NOVA("attack_petal_nova", null, 29, 13, 1.0f, true, 150, 150, 10),
    TOXIC_SPIT("attack_toxic_spit", "attack_toxic_spit_left", 26, 12, 1.0f, true, 130, 130, 11),
    ROOT_LASH("attack_root_lash", null, 30, 16, 1.0f, true, 180, 160, 15),
    SAKURA_BLOOM("attack_sakura_bloom", null, 32, 17, 1.0f, true, 240, 200, 17),
    IMPALE_RAM("attack_impale_ram", null, 39, 16, 1.0f, true, 140, 140, 14),
    PHASE2_TRANSITION("phase2_transition", null, 60, 36, 1.0f, false, 0, 0, 0);

    public final String animName;
    public final String leftAnimName;
    public final int durationTicks;
    public final int impactElapsedTicks;
    public final float animSpeed;
    public final boolean regularSkill;
    public final int cdPhase1;
    public final int cdPhase2;
    public final int weight;

    BossSkill(
        String animName,
        String leftAnimName,
        int durationTicks,
        int impactElapsedTicks,
        float animSpeed,
        boolean regularSkill,
        int cdPhase1,
        int cdPhase2,
        int weight
    ) {
        this.animName = animName;
        this.leftAnimName = leftAnimName;
        this.durationTicks = durationTicks;
        this.impactElapsedTicks = impactElapsedTicks;
        this.animSpeed = animSpeed;
        this.regularSkill = regularSkill;
        this.cdPhase1 = cdPhase1;
        this.cdPhase2 = cdPhase2;
        this.weight = weight;
    }

    public boolean isTwinCombo() {
        return this == TWIN_COMBO_1 || this == TWIN_COMBO_2 || this == TWIN_COMBO_3 || this == TWIN_COMBO_4;
    }

    public boolean isMobileCast() {
        return this == ROOT_LASH || this == TOXIC_SPIT || this == PETAL_NOVA || this == SAKURA_BLOOM;
    }
}
