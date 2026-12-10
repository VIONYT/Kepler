package org.alexdev.kepler.game.purse;

import java.util.ArrayList;
import java.util.List;

public class Voucher {
    public final int credits;
    public final List<String> items;
    private final boolean singleUse;
    private final boolean allowNewUsers;
    
    public Voucher(int voucherCredits, boolean singleUse, boolean allowNewUsers) {
        credits = voucherCredits;
        items = new ArrayList<>();
        this.singleUse = singleUse;
        this.allowNewUsers = allowNewUsers;
    }
    
    public int getCredits() {
        return credits;
    }
    
    public List<String> getItems() {
        return items;
    }

    /**
     * Is this voucher deleted after it has been redeemed once?
     *
     * @return true, if successful
     */
    public boolean isSingleUse() {
        return singleUse;
    }

    /**
     * Should users less than a day old be able to redeem this?
     *
     * @return true, if successful
     */
    public boolean isAllowNewUsers() {
        return allowNewUsers;
    }
}
