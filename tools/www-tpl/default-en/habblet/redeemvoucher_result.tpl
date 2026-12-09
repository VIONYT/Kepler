{% if voucherResult == 'error' %}
        <div class="redeem-error"> 
            <div class="rounded rounded-red"> 
                Your redeem code could not be found. Please try again.            
						</div> 
        </div>
				{% elseif voucherResult == 'too_new' %}
				<div class="redeem-error"> 
            <div class="rounded rounded-red"> 
                Sorry, your account is too new and cannot redeeem this voucher.            
						</div> 
        </div>
				{% elseif voucherResult == 'items' %}
				<div class="redeem-error"> 
            <div class="rounded rounded-red"> 
                This voucher contains furniture, please redeem it in the purse in the hotel.
						</div> 
        </div>
				{% else %}
				<div class="redeem-success"> 
            <div class="rounded rounded-green"> 
                Voucher redemption success: you received {{ voucherCredits }} coins.
						</div> 
        </div>
				{% endif %}
