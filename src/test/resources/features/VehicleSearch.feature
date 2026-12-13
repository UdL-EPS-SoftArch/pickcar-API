Feature: Vehicle search
  In order to find a vehicle to rent
  As a driver
  I want to search the available vehicles with filters

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B20000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B20000002" owned by "owner@sample.app" with status "PENDING"
    And There is a vehicle with plate "1111AAA" for company "B20000001" with status "ACTIVE"
    And There is a vehicle with plate "2222BBB" for company "B20000001" with status "PENDING"
    And There is a vehicle with plate "3333CCC" for company "B20000002" with status "ACTIVE"
    And There is a vehicle with plate "4444DDD" for company "B20000001" with status "ACTIVE"
    And The vehicle with plate "1111AAA" has category "SUV", transmission "MANUAL", daily price 5000 and pickup point 1
    And The vehicle with plate "4444DDD" has category "SEDAN", transmission "AUTOMATIC", daily price 9000 and pickup point 2
    And I login as "driver@sample.app" with password "password"

  Scenario: Search without filters returns only active vehicles of approved companies
    When I search for available vehicles
    Then The response code is 200
    And The search returns the vehicles "1111AAA, 4444DDD"

  Scenario: Search by category
    When I search for available vehicles with:
      | category | SUV |
    Then The search returns the vehicles "1111AAA"

  Scenario: Search by transmission ignores case
    When I search for available vehicles with:
      | transmission | automatic |
    Then The search returns the vehicles "4444DDD"

  Scenario: Search by max daily price includes the limit
    When I search for available vehicles with:
      | maxDailyPriceCents | 5000 |
    Then The search returns the vehicles "1111AAA"

  Scenario: Search returns available vehicles in a location
    When I search for available vehicles with:
      | pickupPointId | 1 |
    Then The response code is 200
    And The search returns the vehicles "1111AAA"

  Scenario: Vehicles from other locations are not shown
    When I search for available vehicles with:
      | pickupPointId | 2 |
    Then The search returns the vehicles "4444DDD"

  Scenario: Search with no vehicles in the location
    When I search for available vehicles with:
      | pickupPointId | 99 |
    Then The response code is 200
    And The search returns no vehicles

  Scenario Outline: A <vehicleStatus> vehicle of a <companyStatus> company is not shown
    Given There is a company with CIF "B20000003" owned by "owner@sample.app" with status "<companyStatus>"
    And There is a vehicle with plate "5555EEE" for company "B20000003" with status "<vehicleStatus>"
    And The vehicle with plate "5555EEE" has category "SUV", transmission "MANUAL", daily price 5000 and pickup point 3
    When I search for available vehicles with:
      | pickupPointId | 3 |
    Then The response code is 200
    And The search returns no vehicles

    Examples:
      | vehicleStatus | companyStatus |
      | PENDING       | APPROVED      |
      | PAUSED        | APPROVED      |
      | REJECTED      | APPROVED      |
      | RETIRED       | APPROVED      |
      | ACTIVE        | PENDING       |
      | ACTIVE        | REJECTED      |
      | ACTIVE        | SUSPENDED     |

  Scenario: Search with combined filters that match nothing
    When I search for available vehicles with:
      | category     | SUV       |
      | transmission | AUTOMATIC |
    Then The response code is 200
    And The search returns no vehicles

  Scenario Outline: A <status> booking overlapping the requested dates excludes the vehicle
    Given There is a "<status>" booking of vehicle "1111AAA" from "2026-12-10T10:00:00Z" to "2026-12-12T10:00:00Z"
    When I search for available vehicles with:
      | pickupTime | 2026-12-11T10:00:00Z |
      | returnTime | 2026-12-13T10:00:00Z |
    Then The search returns the vehicles "4444DDD"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | ACTIVE          |

  Scenario: A cancelled booking does not block the vehicle
    Given There is a "CANCELLED" booking of vehicle "1111AAA" from "2026-12-10T10:00:00Z" to "2026-12-12T10:00:00Z"
    When I search for available vehicles with:
      | pickupTime | 2026-12-11T10:00:00Z |
      | returnTime | 2026-12-13T10:00:00Z |
    Then The search returns the vehicles "1111AAA, 4444DDD"

  Scenario: A booking ending exactly when the pickup starts does not block the vehicle
    Given There is a "CONFIRMED" booking of vehicle "1111AAA" from "2026-12-10T10:00:00Z" to "2026-12-12T10:00:00Z"
    When I search for available vehicles with:
      | pickupTime | 2026-12-12T10:00:00Z |
      | returnTime | 2026-12-14T10:00:00Z |
    Then The search returns the vehicles "1111AAA, 4444DDD"

  Scenario Outline: Invalid search parameter <param> is rejected
    When I search for available vehicles with:
      | <param> | <value> |
    Then The response code is 400

    Examples:
      | param              | value      |
      | pickupTime         | not-a-date |
      | returnTime         | 2026-13-45 |
      | pickupPointId      | abc        |
      | maxDailyPriceCents | cheap      |

  Scenario: Anonymous users cannot search
    Given I'm not logged in
    When I search for available vehicles
    Then The response code is 401
