Feature: Fleet maintenance
  In order to keep my fleet under control
  As a company owner
  I want only my company to manage my vehicles, correct their data and decide when they can be rented

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "another@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B87654321" owned by "another@sample.app" with status "APPROVED"

  # Permissions

  Scenario Outline: A <role> who does not own the company cannot add vehicles to it
    Given The user "driver@sample.app" has role "<role>"
    And I login as "driver@sample.app" with password "password"
    When I create a vehicle with plate "1234ABC" for company "B12345678" with status "PENDING"
    Then The response code is 400
    And There is no vehicle with plate "1234ABC"

    Examples:
      | role          |
      | DRIVER        |
      | COMPANY_STAFF |

  Scenario Outline: A <role> who does not own the company cannot <action> its vehicles
    Given The user "driver@sample.app" has role "<role>"
    And There is a vehicle with plate "1234ABC" for company "B12345678" with status "<status>"
    And I act as the user "driver@sample.app"
    When I <action> the vehicle with plate "1234ABC"
    Then The fleet operation fails with "Only the owner or a fleet manager of the company, or an ADMIN, can manage its fleet"
    And The vehicle with plate "1234ABC" has status "<status>"

    Examples:
      | role          | action | status |
      | DRIVER        | pause  | ACTIVE |
      | COMPANY_STAFF | pause  | ACTIVE |
      | COMPANY_STAFF | resume | PAUSED |
      | COMPANY_STAFF | retire | ACTIVE |

  Scenario: Owners only see the vehicles of their own company
    Given There is a vehicle with plate "1234ABC" for company "B12345678"
    And There is a vehicle with plate "5678DEF" for company "B87654321"
    And I login as "owner@sample.app" with password "password"
    When I list the vehicles
    Then The response code is 200
    And The list contains only the vehicles "1234ABC"

  Scenario Outline: The vehicle of another company cannot be edited by <user>
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And I login as "<user>" with password "password"
    When I set "dailyPriceCents" of the vehicle with plate "1234ABC" to "100"
    Then The response code is 404
    And The vehicle with plate "1234ABC" has a daily price of 8000 cents

    Examples:
      | user               |
      | another@sample.app |
      | driver@sample.app  |

  Scenario: A vehicle cannot be edited without logging in
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And I'm not logged in
    When I set "dailyPriceCents" of the vehicle with plate "1234ABC" to "100"
    Then The response code is 401
    And The vehicle with plate "1234ABC" has a daily price of 8000 cents

  # Editing

  Scenario: A new price applies to future bookings only
    Given There is a driver profile for user "driver@sample.app" with status "APPROVED"
    And There is a driver profile for user "another@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And I act as the user "driver@sample.app"
    And I start a booking of vehicle "1234ABC" for driver "driver@sample.app" starting in 10 days for 2 days
    And The booking operation succeeds
    And I act as the user "owner@sample.app"
    When I update the daily price of the vehicle with plate "1234ABC" to 10000 cents
    Then The fleet operation succeeds
    And The booking of driver "driver@sample.app" has daily price 8000, extras 0, taxes 3360 and total 19360 with deposit 20000
    Given I act as the user "another@sample.app"
    When I start a booking of vehicle "1234ABC" for driver "another@sample.app" starting in 20 days for 2 days
    Then The booking operation succeeds
    And The started booking has daily price 10000, extras 0, taxes 4200 and total 24200 with deposit 20000

  Scenario Outline: Invalid changes to a vehicle are rejected
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And I login as "owner@sample.app" with password "password"
    When I set "<field>" of the vehicle with plate "1234ABC" to "<value>"
    Then The response code is 400
    And The error message is "<message>"
    And The vehicle with plate "1234ABC" has "<field>" set to "<current>"

    Examples:
      | field           | value | message                            | current |
      | brand           |       | must not be blank                  | Sample  |
      | seats           | 0     | must be greater than 0             | 5       |
      | dailyPriceCents | -1    | must be greater than or equal to 0 | 8000    |

  Scenario: A rejected vehicle is corrected, resubmitted and approved
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "REJECTED"
    And There is a document with file name "itv.pdf" uploaded by "owner@sample.app"
    And I login as "owner@sample.app" with password "password"
    When I set "seats" of the vehicle with plate "1234ABC" to "4"
    Then The response code is 200
    And The vehicle with plate "1234ABC" has "seats" set to "4"
    And The vehicle with plate "1234ABC" has status "REJECTED"
    Given I act as the user "owner@sample.app"
    When I resubmit the vehicle with plate "1234ABC" with the document "itv.pdf"
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has status "PENDING"
    Given I login as "admin@sample.app" with password "password"
    When I change the status of the vehicle with plate "1234ABC" to "ACTIVE"
    Then The response code is 200
    And The vehicle with plate "1234ABC" has status "ACTIVE"

  Scenario: A retired vehicle cannot be updated
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "RETIRED"
    And I act as the user "owner@sample.app"
    When I update the daily price of the vehicle with plate "1234ABC" to 9500 cents
    Then The fleet operation fails with "A RETIRED vehicle cannot be updated"
    And The vehicle with plate "1234ABC" has a daily price of 8000 cents

  # Availability

  Scenario: Pausing hides the vehicle but keeps its bookings, and resuming lists it again
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "CONFIRMED"
    And I login as "driver@sample.app" with password "password"
    And I act as the user "owner@sample.app"
    When I pause the vehicle with plate "1234ABC"
    Then The fleet operation succeeds
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    When I search for available vehicles
    Then The search returns no vehicles
    Given I act as the user "owner@sample.app"
    When I resume the vehicle with plate "1234ABC"
    Then The fleet operation succeeds
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    When I search for available vehicles
    Then The search returns the vehicles "1234ABC"

  Scenario Outline: A <status> vehicle cannot be changed with <action>
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "<status>"
    And I act as the user "owner@sample.app"
    When I <action> the vehicle with plate "1234ABC"
    Then The fleet operation fails with "<message>"
    And The vehicle with plate "1234ABC" has status "<status>"

    Examples:
      | status   | action | message                                       |
      | PAUSED   | pause  | Only ACTIVE vehicles can be paused            |
      | REJECTED | pause  | Only ACTIVE vehicles can be paused            |
      | RETIRED  | pause  | Only ACTIVE vehicles can be paused            |
      | PENDING  | resume | Only PAUSED vehicles can be resumed           |
      | REJECTED | resume | Only PAUSED vehicles can be resumed           |
      | RETIRED  | resume | Only PAUSED vehicles can be resumed           |
      | REJECTED | retire | Only ACTIVE or PAUSED vehicles can be retired |
      | RETIRED  | retire | Only ACTIVE or PAUSED vehicles can be retired |

  Scenario Outline: A vehicle with a <booking> booking cannot be retired
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "<booking>"
    And I act as the user "owner@sample.app"
    When I retire the vehicle with plate "1234ABC"
    Then The fleet operation fails with "A vehicle with open bookings cannot be retired"
    And The vehicle with plate "1234ABC" has status "ACTIVE"

    Examples:
      | booking         |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | ACTIVE          |

  Scenario: A vehicle that has not been returned on time cannot be retired
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And There is a "ACTIVE" booking of vehicle "1234ABC" from "2026-01-10T10:00:00Z" to "2026-01-12T10:00:00Z"
    And I act as the user "owner@sample.app"
    When I retire the vehicle with plate "1234ABC"
    Then The fleet operation fails with "A vehicle with open bookings cannot be retired"
    And The vehicle with plate "1234ABC" has status "ACTIVE"

  Scenario Outline: A vehicle whose only booking is <booking> can be retired
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "<booking>"
    And I act as the user "owner@sample.app"
    When I retire the vehicle with plate "1234ABC"
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has status "RETIRED"

    Examples:
      | booking   |
      | COMPLETED |
      | CANCELLED |
      | EXPIRED   |

  Scenario: An admin cannot retire a vehicle with bookings through the API either
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "CONFIRMED"
    And I login as "admin@sample.app" with password "password"
    When I change the status of the vehicle with plate "1234ABC" to "RETIRED"
    Then The response code is 409
    And The error message is "A vehicle with open bookings cannot be retired"
    And The vehicle with plate "1234ABC" has status "ACTIVE"

  Scenario: Not even an admin can reactivate a retired vehicle
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "RETIRED"
    And I login as "admin@sample.app" with password "password"
    When I change the status of the vehicle with plate "1234ABC" to "ACTIVE"
    Then The response code is 400
    And The error message is "Invalid status transition: RETIRED -> ACTIVE"
    And The vehicle with plate "1234ABC" has status "RETIRED"
