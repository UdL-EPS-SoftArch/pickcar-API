Feature: Incident deposit retention and resolution
  In order to settle the damage of a rental fairly
  As an ADMIN, the driver of a booking or the company that owns the vehicle
  I want the deposit kept while any incident is open and settled with the deductions once all are resolved

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B14600001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1460AAA" for company "B14600001" with status "ACTIVE"
    And There is a booking of vehicle "1460AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"

  # Retention

  Scenario: The deposit is kept at check-out while an incident is open
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |

  Scenario: The deposit is kept until every incident of the booking is resolved
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The booking of driver "driver@sample.app" has a "LATE_RETURN" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The "DAMAGE" incident of the booking of driver "driver@sample.app" is under review
    And The "LATE_RETURN" incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the "DAMAGE" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |
    When I resolve the "LATE_RETURN" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 2000 and resolution "Five hours late"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_CAPTURE | SUCCEEDED | 7000        |
      | DEPOSIT_RELEASE | SUCCEEDED | 23000       |

  # Resolution and settlement

  Scenario: Resolving the last incident after check-out captures the deduction and releases the rest
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then The booking operation succeeds
    And The incident of the booking of driver "driver@sample.app" was resolved by "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_CAPTURE | SUCCEEDED | 5000        |
      | DEPOSIT_RELEASE | SUCCEEDED | 25000       |

  Scenario Outline: Without deduction the whole deposit is released, and a full deduction captures it all
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <deduction> and resolution "Settled"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |
      | <type>       | SUCCEEDED | 30000       |

    Examples:
      | deduction | type            |
      | 0         | DEPOSIT_RELEASE |
      | 30000     | DEPOSIT_CAPTURE |

  Scenario: An incident resolved before check-out is settled at check-out
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    And I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |
    And I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_CAPTURE | SUCCEEDED | 5000        |
      | DEPOSIT_RELEASE | SUCCEEDED | 25000       |

  Scenario: The resolution is audited and notified to the driver and the company
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then The booking operation succeeds
    And There is an audit entry "RESOLVE_INCIDENT" for entity type "Incident" by "admin@sample.app"
    And "driver@sample.app" receives an incident resolution email for the booking of driver "driver@sample.app" containing "50.00 EUR"
    And "owner@sample.app" receives an incident resolution email for the booking of driver "driver@sample.app" containing "Repair of the door"

  # Deduction rules

  Scenario Outline: The deductions of a booking cannot exceed its held deposit
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The booking of driver "driver@sample.app" has a "LATE_RETURN" incident reported by "owner@sample.app"
    And The "DAMAGE" incident of the booking of driver "driver@sample.app" is under review
    And The "LATE_RETURN" incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    And I resolve the "DAMAGE" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <first> and resolution "Repair of the door"
    When I resolve the "LATE_RETURN" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <second> and resolution "Late return"
    Then The booking operation fails with "The deductions exceed the deposit held"
    And The "LATE_RETURN" incident of the booking of driver "driver@sample.app" has status "UNDER_REVIEW"

    Examples:
      | first | second |
      | 0     | 30001  |
      | 20000 | 10001  |

  Scenario: No deduction can be taken once the deposit has been released
    Given I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then The booking operation fails with "The booking has no deposit held to deduct from"
    And The incident of the booking of driver "driver@sample.app" has status "UNDER_REVIEW"

  Scenario: A denied resolution keeps the deposit held and is audited as a security event
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "owner@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "owner@sample.app" with deduction 0 and resolution "Nothing to pay"
    Then The booking operation is denied
    And There is an audit entry "ACCESS_DENIED" for entity type "Incident"
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |
