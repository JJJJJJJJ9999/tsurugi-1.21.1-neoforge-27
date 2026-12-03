package net.tsurugi.client;

import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

/**
 * The six sword-arm animations (Jodan / Chudan / Gedan, each on the ground and in the air), built in code with the
 * Player Animator API. Everything you would want to tune is in {@link #POSE}.
 *
 * <p>Angles are radians, as vanilla uses them for model parts (arm pitch negative = arm raised forward; yaw turns the
 * arm sideways; roll swings it out). The arm positions the hand; the "item" rotation then turns the sword itself in the
 * hand. Left-handed players get the same pose mirrored.
 */
public final class StancePoses {
    private StancePoses() {}

    /** {armPitch, armYaw, armRoll, itemPitch, itemYaw, itemRoll} per [stance - 1][0 = ground, 1 = air]. */
    private static final float[][][] POSE = {
            // JODAN: hand up by the shoulder, sword standing up over it
            {{-1.00F, -0.35F, 0.00F, 1.90F, 0.00F, 0.00F},
             {-1.30F, -0.35F, 0.00F, 2.10F, 0.00F, 0.00F}},
            // CHUDAN: arm out in front, sword thrust forward along it
            {{-1.45F, -0.05F, 0.00F, 0.80F, 0.00F, 0.00F},
             {-1.57F, -0.05F, 0.00F, 0.80F, 0.00F, 0.00F}},
            // GEDAN: arm low and back, sword hanging point-down, ready to swing up
            {{0.40F, 0.15F, 0.20F, -2.60F, 0.00F, 0.00F},
             {0.70F, 0.15F, 0.25F, -2.60F, 0.00F, 0.00F}},
    };

    /** stance: 1 jodan, 2 chudan, 3 gedan. */
    public static KeyframeAnimation build(int stance, boolean air, boolean left) {
        float[] p = POSE[stance - 1][air ? 1 : 0];
        KeyframeAnimation.AnimationBuilder b = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        b.setName("tsurugi_stance_" + stance + (air ? "_air" : "_ground") + (left ? "_left" : "_right"));
        boolean thrust = stance == 2;
        int len = thrust ? 12 : 24;
        b.beginTick = 0;
        b.endTick = len;
        b.stopTick = len;
        b.isLooped = true;
        b.returnTick = 0;
        float mirror = left ? -1.0F : 1.0F;
        StateCollection arm = left ? b.leftArm : b.rightArm;
        StateCollection item = left ? b.leftItem : b.rightItem;
        // arm pitch: a thrust loop for chudan (pull back, snap out, ease back), a slow sway for the others
        float a = p[0];
        if (thrust) {
            put(arm.pitch, new int[]{0, 3, len}, new float[]{a + 0.20F, a - 0.12F, a + 0.20F},
                    new Ease[]{Ease.OUTQUAD, Ease.INOUTSINE, Ease.INOUTSINE});
        } else {
            float sway = air ? 0.07F : 0.04F;
            put(arm.pitch, new int[]{0, len / 2, len}, new float[]{a, a + sway, a},
                    new Ease[]{Ease.INOUTSINE, Ease.INOUTSINE, Ease.INOUTSINE});
        }
        hold(arm.yaw, len, p[1] * mirror);
        hold(arm.roll, len, p[2] * mirror);
        hold(item.pitch, len, p[3]);
        hold(item.yaw, len, p[4] * mirror);
        hold(item.roll, len, p[5] * mirror);
        return b.build();
    }

    private static void hold(State s, int len, float v) {
        put(s, new int[]{0, len}, new float[]{v, v}, new Ease[]{Ease.CONSTANT, Ease.CONSTANT});
    }

    private static void put(State s, int[] ticks, float[] values, Ease[] eases) {
        s.setEnabled(true);
        for (int i = 0; i < ticks.length; i++) s.addKeyFrame(ticks[i], values[i], eases[i]);
    }
}
