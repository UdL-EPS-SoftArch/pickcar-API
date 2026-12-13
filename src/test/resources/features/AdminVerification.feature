Feature: Admin verification
  In order to only let trusted drivers, companies and vehicles operate
  As an administrator
  I want to approve or reject them after reviewing their data

  Background:
    Given There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "owner@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app"
    And There is a company with CIF "B10000001" owned by "owner@sample.app" with status "PENDING"
    And There is a company with CIF "B10000002" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B10000003" owned by "owner@sample.app" with status "REJECTED"
    And There is a vehicle with plate "1111AAA" for company "B10000002" with status "PENDING"
    And There is a vehicle with plate "2222BBB" for company "B10000001" with status "PENDING"
    And There is a vehicle with plate "3333CCC" for company "B10000003" with status "PENDING"

  # Drivers

  Scenario: Admin approves a driver with both licence sides uploaded
    Given The licence front side of the driver profile for user "driver@sample.app" is uploaded
    And The licence back side of the driver profile for user "driver@sample.app" is uploaded
    And I am authenticated as an ADMIN
    When I approve the driver profile for user "driver@sample.app"
    Then The verification succeeds
    And The driver profile for user "driver@sample.app" has verification status "APPROVED"

  Scenario: Admin cannot approve a driver without the licence back side
    Given The licence front side of the driver profile for user "driver@sample.app" is uploaded
    And I am authenticated as an ADMIN
    When I approve the driver profile for user "driver@sample.app"
    Then The verification fails with "both licence sides"
    And The driver profile for user "driver@sample.app" has verification status "PENDING"

  Scenario: Admin cannot approve a driver without any licence side
    Given I am authenticated as an ADMIN
    When I approve the driver profile for user "driver@sample.app"
    Then The verification fails with "both licence sides"
    And The driver profile for user "driver@sample.app" has verification status "PENDING"

  Scenario: Admin rejects a driver with a reason
    Given I am authenticated as an ADMIN
    When I reject the driver profile for user "driver@sample.app" with reason "Blurry licence"
    Then The verification succeeds
    And The driver profile for user "driver@sample.app" has verification status "REJECTED"
    And The driver profile for user "driver@sample.app" has rejection reason "Blurry licence"

  Scenario: Admin cannot reject a driver without a reason
    Given I am authenticated as an ADMIN
    When I reject the driver profile for user "driver@sample.app" with reason " "
    Then The verification fails with "Rejection reason is required"
    And The driver profile for user "driver@sample.app" has verification status "PENDING"

  Scenario: Admin cannot review a driver that is not pending
    Given The driver profile for user "driver@sample.app" is set to status "REJECTED"
    And I am authenticated as an ADMIN
    When I approve the driver profile for user "driver@sample.app"
    Then The verification fails with "Only PENDING driver profiles can be reviewed"

  Scenario: Admin cannot review a driver that does not exist
    Given I am authenticated as an ADMIN
    When I approve a driver profile that does not exist
    Then The verification fails with "DriverProfile not found"

  Scenario: A driver cannot approve a driver profile
    Given The licence front side of the driver profile for user "driver@sample.app" is uploaded
    And The licence back side of the driver profile for user "driver@sample.app" is uploaded
    And I am authenticated as a DRIVER
    When I approve the driver profile for user "driver@sample.app"
    Then The verification is denied
    And The driver profile for user "driver@sample.app" has verification status "PENDING"

  # Companies

  Scenario: Admin approves a pending company
    Given I am authenticated as an ADMIN
    When I approve the company with CIF "B10000001"
    Then The verification succeeds
    And The company with CIF "B10000001" has status "APPROVED"

  Scenario: Admin rejects a pending company with a reason
    Given I am authenticated as an ADMIN
    When I reject the company with CIF "B10000001" with reason "Invalid insurance"
    Then The verification succeeds
    And The company with CIF "B10000001" has status "REJECTED"
    And The company with CIF "B10000001" has rejection reason "Invalid insurance"

  Scenario: Admin cannot reject a company without a reason
    Given I am authenticated as an ADMIN
    When I reject the company with CIF "B10000001" with reason ""
    Then The verification fails with "Rejection reason is required"
    And The company with CIF "B10000001" has status "PENDING"

  Scenario: Admin cannot review a company that is not pending
    Given I am authenticated as an ADMIN
    When I approve the company with CIF "B10000003"
    Then The verification fails with "Only PENDING companies can be reviewed"
    And The company with CIF "B10000003" has status "REJECTED"

  Scenario: A driver cannot reject a company
    Given I am authenticated as a DRIVER
    When I reject the company with CIF "B10000001" with reason "Invalid insurance"
    Then The verification is denied
    And The company with CIF "B10000001" has status "PENDING"

  # Vehicles

  Scenario: Admin approves a vehicle from an approved company
    Given I am authenticated as an ADMIN
    When I approve the vehicle with plate "1111AAA"
    Then The verification succeeds
    And The vehicle with plate "1111AAA" has status "ACTIVE"

  Scenario: Admin cannot approve a vehicle from a pending company
    Given I am authenticated as an ADMIN
    When I approve the vehicle with plate "2222BBB"
    Then The verification fails with "non-approved company"
    And The vehicle with plate "2222BBB" has status "PENDING"

  Scenario: Admin cannot approve a vehicle from a rejected company
    Given I am authenticated as an ADMIN
    When I approve the vehicle with plate "3333CCC"
    Then The verification fails with "non-approved company"
    And The vehicle with plate "3333CCC" has status "PENDING"

  Scenario: Admin rejects a vehicle with a reason
    Given I am authenticated as an ADMIN
    When I reject the vehicle with plate "2222BBB" with reason "Missing ITV"
    Then The verification succeeds
    And The vehicle with plate "2222BBB" has status "REJECTED"

  Scenario: Admin cannot reject a vehicle without a reason
    Given I am authenticated as an ADMIN
    When I reject the vehicle with plate "1111AAA" with reason ""
    Then The verification fails with "Rejection reason is required"
    And The vehicle with plate "1111AAA" has status "PENDING"

  Scenario: Admin cannot review a vehicle that is not pending
    Given There is a vehicle with plate "4444DDD" for company "B10000002" with status "ACTIVE"
    And I am authenticated as an ADMIN
    When I reject the vehicle with plate "4444DDD" with reason "Missing ITV"
    Then The verification fails with "Only PENDING vehicles can be reviewed"
    And The vehicle with plate "4444DDD" has status "ACTIVE"

  Scenario: A driver cannot approve a vehicle
    Given I am authenticated as a DRIVER
    When I approve the vehicle with plate "1111AAA"
    Then The verification is denied
    And The vehicle with plate "1111AAA" has status "PENDING"

  # Permissions

  Scenario: A company staff member cannot approve a company
    Given I am authenticated as a COMPANY_STAFF
    When I approve the company with CIF "B10000001"
    Then The verification is denied
    And The company with CIF "B10000001" has status "PENDING"

  Scenario: An unauthenticated user cannot approve a vehicle
    Given I'm not logged in
    When I approve the vehicle with plate "1111AAA"
    Then The verification requires authentication
    And The vehicle with plate "1111AAA" has status "PENDING"

  # Audit log

  Scenario: Approving a company is audited
    Given There is a registered admin with email "admin@sample.app" and password "password"
    And I am authenticated as an ADMIN
    When I approve the company with CIF "B10000001"
    Then The verification succeeds
    And There is an audit entry "APPROVE" for the company with CIF "B10000001" by "admin@sample.app"

  Scenario: Rejecting a driver profile is audited
    Given There is a registered admin with email "admin@sample.app" and password "password"
    And I am authenticated as an ADMIN
    When I reject the driver profile for user "driver@sample.app" with reason "Blurry licence"
    Then The verification succeeds
    And There is an audit entry "REJECT" for the driver profile of user "driver@sample.app" by "admin@sample.app"

  Scenario: A failed review is not audited as an approval
    Given I am authenticated as an ADMIN
    When I approve the vehicle with plate "2222BBB"
    Then The verification fails with "non-approved company"
    And There is no audit entry "APPROVE" for the vehicle with plate "2222BBB"

  Scenario: A denied review is audited as a security event
    Given I am authenticated as a COMPANY_STAFF
    When I reject the vehicle with plate "1111AAA" with reason "Missing ITV"
    Then The verification is denied
    And There is an audit entry "ACCESS_DENIED" for entity type "Vehicle"
