package org.alexdev.kepler.messages.incoming.purse;

import org.alexdev.kepler.game.catalogue.CatalogueItem;
import org.alexdev.kepler.game.catalogue.voucher.VoucherManager;
import org.alexdev.kepler.game.catalogue.voucher.VoucherRedeemStatus;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.messages.outgoing.user.ALERT;
import org.alexdev.kepler.messages.outgoing.purse.VOUCHER_REDEEM_ERROR;
import org.alexdev.kepler.messages.outgoing.purse.VOUCHER_REDEEM_ERROR.RedeemError;
import org.alexdev.kepler.messages.outgoing.purse.VOUCHER_REDEEM_OK;
import org.alexdev.kepler.messages.outgoing.user.currencies.CREDIT_BALANCE;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class REDEEM_VOUCHER implements MessageEvent {

    @Override
    public void handle(Player player, NettyRequest reader) throws SQLException {
        if (!player.isLoggedIn()) {
            return;
        }

        List<CatalogueItem> redeemedItems = new ArrayList<>();
        AtomicInteger redeemedCredits = new AtomicInteger(0);

        var status = VoucherManager.getInstance().redeem(player, reader.readString(), redeemedItems, redeemedCredits);

        if (status == VoucherRedeemStatus.FAILURE) {
            player.send(new VOUCHER_REDEEM_ERROR(RedeemError.INVALID));
            return;
        }

        if (status == VoucherRedeemStatus.FAILURE_NEW_ACCOUNT) {
            player.send(new ALERT("Sorry, your account is too new and cannot redeem this voucher"));
            return;
        }

        player.send(new VOUCHER_REDEEM_OK(redeemedItems));

        if (redeemedItems.size() > 0) {
            player.getInventory().getView("new");
        }

        //This voucher gives credits, so update credits balance
        if (redeemedCredits.get() > 0) {
            player.send(new CREDIT_BALANCE(player.getDetails()));
        }
    }
}
