package cat.udl.eps.softarch.demo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

/**
 * Prices frozen when a booking is made, so later changes to the vehicle's
 * price or extras never alter an existing booking. Amounts in cents.
 */
@Embeddable
@Data
public class PriceSnapshot {

    @PositiveOrZero
    @Column(name = "snapshot_daily_price_cents")
    private Integer dailyPriceCents;

    @PositiveOrZero
    @Column(name = "snapshot_extras_cents")
    private Integer extrasCents;

    @PositiveOrZero
    @Column(name = "snapshot_taxes_cents")
    private Integer taxesCents;
}
