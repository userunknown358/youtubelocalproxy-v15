package com.viitube.proxy;

public final class AppVersionRangeProbe {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        AppVersion first = AppVersion.parse("16.01.00");
        AppVersion sixteenForty = AppVersion.parse("16.40.36");
        AppVersion fifteenThirtyThree = AppVersion.parse("15.33.34");
        AppVersion fifteenThirtyTwo = AppVersion.parse("15.32.99");
        AppVersion fifteenFortyNine = AppVersion.parse("15.49.99");
        AppVersion reference = AppVersion.parse("17.03.38");
        AppVersion last = AppVersion.parse("17.39.99");
        AppVersion next = AppVersion.parse("17.40.00");

        check(first.inKnownRange() && first.hasSectionWatchMetadata()
                        && first.hasAddPivot() && first.hasUploadPivot()
                        && first.hasModernLayoutFamily(),
                "16.01 must use the supported 16.x protobuf family");
        check(fifteenThirtyThree.hasWatchCommentsPreview()
                        && first.hasWatchCommentsPreview()
                        && sixteenForty.hasWatchCommentsPreview(),
                "the collapsed comments container must be enabled for 15.33 and 16.x clients");
        check(fifteenThirtyThree.hasClassicPivotBar() && !sixteenForty.hasClassicPivotBar(),
                "15.33 Library rows must stay distinct from the 16.x Library layout");
        check(!fifteenThirtyTwo.hasWatchCommentsPreview(),
                "clients before 15.33 must not receive the collapsed comments container");
        check(sixteenForty.inKnownRange() && sixteenForty.hasModernLayoutFamily(),
                "16.40.36 must use the same modern layout family as 17.03");
        check(!fifteenFortyNine.hasModernLayoutFamily(),
                "15.49 must keep the separate legacy layout");
        check(reference.inKnownRange() && reference.hasAddPivot(),
                "17.03 must remain in the supported protobuf family");
        check(last.inKnownRange() && last.hasAddPivot(),
                "17.39 must be the inclusive end of the supported range");
        check(!next.inKnownRange() && !next.hasAddPivot(),
                "17.40 must be outside the supported range");

        System.out.println("PASS: 16.01 through 17.39 are supported; 17.40 is outside the range");
    }
}
