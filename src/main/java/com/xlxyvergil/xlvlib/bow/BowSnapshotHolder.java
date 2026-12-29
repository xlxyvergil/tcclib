package com.xlxyvergil.xlvlib.bow;

/** Implemented by arrows; a snapshot is attached before the projectile is spawned. */
public interface BowSnapshotHolder {
    BowContracts.Snapshot xlvlib$getBowSnapshot();
    void xlvlib$setBowSnapshot(BowContracts.Snapshot snapshot);
}
