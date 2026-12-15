package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;

import java.util.List;

/**
 * Differences between the check-in and the check-out of a booking (#107), computed by
 * InspectionService#compare. A lower fuel level is only reported here: it is never charged
 * automatically.
 *
 * @param distanceKm           check-out mileage minus check-in mileage
 * @param fuelLower            whether the vehicle was returned with less fuel than at check-in
 * @param photos               the REQUIRED photos of each position, check-in and check-out side by side
 * @param checkInDamagePhotos  the DAMAGE photos taken at check-in (damage the vehicle already had)
 * @param checkInDamageNotes   the damage notes written at check-in, if any
 */
public record InspectionComparison(
        Long bookingId,
        Inspection checkIn,
        Inspection checkOut,
        int distanceKm,
        boolean fuelLower,
        List<PhotoPair> photos,
        List<InspectionPhoto> checkInDamagePhotos,
        String checkInDamageNotes) {

    /** The check-in and check-out photos of one position. */
    public record PhotoPair(InspectionPhoto.Position position, InspectionPhoto checkIn, InspectionPhoto checkOut) {
    }
}
