package com.viitube.proxy;

import java.io.File;
import java.util.Comparator;

/** File age ordering for cache trimming. */
final class DiskCacheFileComparator implements Comparator<File> {
    @Override public int compare(File a, File b) {
        long x = a.lastModified();
        long y = b.lastModified();
        return x < y ? -1 : x > y ? 1 : 0;
    }
}
