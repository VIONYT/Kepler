<ul>

    <li class="even icon-purse">
        <div>You Currently Have:</div>
        <span class="purse-balance-amount">{{ playerDetails.credits }} Coins</span>
        <div class="purse-tx"><a href="{{ site.sitePath }}/credits/history">Account transactions</a></div>
    </li>

    <li class="odd">
        <div class="box-content">

            <div>Enter voucher code (without spaces):</div>
            <input type="text" name="voucherCode" value="" id="purse-habblet-redeemcode-string" class="redeemcode" />
            <a href="#" id="purse-redeemcode-button" class="new-button purse-icon" style="float:left"><b><span></span>Enter</b><i></i></a>
        </div>
    </li>
</ul>
<div id="purse-redeem-result">
{% include "habblet/redeemvoucher_result.tpl" %}
</div>
