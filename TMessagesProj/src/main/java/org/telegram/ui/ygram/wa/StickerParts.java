package org.telegram.ui.ygram.wa;

/** Balanced ranges prevent a final pack with just one or two stickers. */
final class StickerParts {
    private final int total;
    final int count;
    private int current;

    StickerParts(int total) {
        if (!supported(total)) throw new IllegalArgumentException("Unsupported sticker count");
        this.total = total;
        count = (total + 29) / 30;
    }

    static boolean supported(int total) {
        return total >= 3 && total <= 300;
    }

    int start(int part) {
        if (part < 0 || part > count) throw new IndexOutOfBoundsException();
        return part * total / count;
    }

    int current() { return current; }

    boolean advance(boolean accepted) {
        if (current >= count) return false;
        current = accepted ? current + 1 : count;
        return current < count;
    }
}
