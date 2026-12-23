Feature: Company lifecycle
  In order to rent out a fleet only while the company is trusted
  As a company owner and as an administrator
  I want companies registered pending, their documents reviewed and their status to control the fleet

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B30000001" owned by "owner@sample.app" with status "APPROVED"

  # Registration

  Scenario: A registered company waits pending in the admin review queue
    Given I login as "owner@sample.app" with password "password"
    And I create a new company with CIF "B12345678" and status "APPROVED"
    And The response code is 201
    And I login as "admin@sample.app" with password "password"
    When I list the companies with status "PENDING"
    Then The response code is 200
    And The company list has the CIFs "B12345678"

  Scenario Outline: A company with a blank <field> is not registered
    Given I login as "owner@sample.app" with password "password"
    When I create a new company with CIF "B12345678" and a blank "<field>"
    Then The response code is 400
    And There is no company with CIF "B12345678"

    Examples:
      | field     |
      | legalName |
      | address   |

  Scenario: Cannot register a company when not authenticated
    Given I'm not logged in
    When I create a new company with CIF "B12345678" and status "PENDING"
    Then The response code is 401
    And There is no company with CIF "B12345678"

  # Company documents

  Scenario: The owner uploads a valid company document
    Given I login as "owner@sample.app" with password "password"
    When I upload the company document "cif.pdf" for company "B30000001"
    Then The response code is 201
    And The new document has status "UPLOADED"
    And The new document is uploaded by "owner@sample.app"
    And The document "cif.pdf" is linked to the company with CIF "B30000001"

  Scenario Outline: A company document with an invalid format or size is rejected
    Given I login as "owner@sample.app" with password "password"
    When I upload the company document "<file>" of type "<type>" and size <size> for company "B30000001"
    Then The response code is 400
    And The error message is "<message>"
    And no document "<file>" is stored

    Examples:
      | file          | type                     | size     | message                                             |
      | insurance.exe | application/x-msdownload | 1024     | Invalid file type                                   |
      | insurance.txt | text/plain               | 1024     | Invalid file type                                   |
      | insurance.pdf | application/pdf          | 10485761 | File size exceeds the maximum allowed size of 10 MB |

  Scenario: The owner re-uploads a company document after an admin rejects it
    Given There is a company document "insurance.pdf" for company "B30000001" uploaded by "owner@sample.app"
    And I login as "admin@sample.app" with password "password"
    And I change the status of the document with file name "insurance.pdf" to "REJECTED"
    And The response code is 200
    And I login as "owner@sample.app" with password "password"
    When I upload the company document "insurance-v2.pdf" for company "B30000001"
    Then The response code is 201
    And The new document has status "UPLOADED"
    And The document "insurance-v2.pdf" is linked to the company with CIF "B30000001"
    And The company document "insurance.pdf" has status "REJECTED"

  # Company status and fleet

  Scenario: An approved company can add vehicles
    Given I login as "owner@sample.app" with password "password"
    When I create a vehicle with plate "1234ABC" for company "B30000001" with status "PENDING"
    Then The response code is 201
    And The vehicle with plate "1234ABC" belongs to company "B30000001"

  Scenario Outline: A <status> company cannot add vehicles
    Given There is a company with CIF "B30000002" owned by "owner@sample.app" with status "<status>"
    And I login as "owner@sample.app" with password "password"
    When I create a vehicle with plate "1234ABC" for company "B30000002" with status "PENDING"
    Then The response code is 400
    And The error message is "Only APPROVED companies can add vehicles"
    And There is no vehicle with plate "1234ABC"

    Examples:
      | status    |
      | PENDING   |
      | REJECTED  |
      | SUSPENDED |

  Scenario: Suspending a company hides its vehicles but keeps its bookings
    Given There is a vehicle with plate "1111AAA" for company "B30000001" with status "ACTIVE"
    And The vehicle with plate "1111AAA" has category "SUV", transmission "MANUAL", daily price 5000 and pickup point 3
    And There is a booking of vehicle "1111AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "CONFIRMED"
    And I am authenticated as an ADMIN
    When I suspend the company with CIF "B30000001"
    Then The verification succeeds
    And The company with CIF "B30000001" has status "SUSPENDED"
    And There is an audit entry "SUSPEND" for the company with CIF "B30000001" by "admin@sample.app"
    And The vehicle with plate "1111AAA" has status "ACTIVE"
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    When I login as "driver@sample.app" with password "password"
    And I search for available vehicles with:
      | pickupPointId | 3 |
    Then The search returns no vehicles
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200

  Scenario: Reinstating a suspended company lists its vehicles again
    Given There is a company with CIF "B30000002" owned by "owner@sample.app" with status "SUSPENDED"
    And There is a vehicle with plate "2222BBB" for company "B30000002" with status "ACTIVE"
    And The vehicle with plate "2222BBB" has category "SUV", transmission "MANUAL", daily price 5000 and pickup point 3
    And I am authenticated as an ADMIN
    When I reinstate the company with CIF "B30000002"
    Then The verification succeeds
    And The company with CIF "B30000002" has status "APPROVED"
    When I login as "driver@sample.app" with password "password"
    And I search for available vehicles with:
      | pickupPointId | 3 |
    Then The search returns the vehicles "2222BBB"

  Scenario: Only an approved company can be suspended
    Given There is a company with CIF "B30000002" owned by "owner@sample.app" with status "PENDING"
    And I am authenticated as an ADMIN
    When I suspend the company with CIF "B30000002"
    Then The verification fails with "Only APPROVED companies can be suspended"
    And The company with CIF "B30000002" has status "PENDING"

  Scenario: Only a suspended company can be reinstated
    Given I am authenticated as an ADMIN
    When I reinstate the company with CIF "B30000001"
    Then The verification fails with "Only SUSPENDED companies can be reinstated"
    And The company with CIF "B30000001" has status "APPROVED"

  Scenario: A company owner cannot suspend a company
    Given I am authenticated as a COMPANY_STAFF
    When I suspend the company with CIF "B30000001"
    Then The verification is denied
    And The company with CIF "B30000001" has status "APPROVED"
