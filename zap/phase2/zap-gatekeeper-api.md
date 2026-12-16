# ZAP Scanning Report

ZAP by [Checkmarx](https://checkmarx.com/).


## Summary of Alerts

| Risk Level | Number of Alerts |
| --- | --- |
| High | 0 |
| Medium | 0 |
| Low | 1 |
| Informational | 3 |




## Insights

| Level | Reason | Site | Description | Statistic |
| --- | --- | --- | --- | --- |
| Medium | Exceeded High | http://byteme-gatekeeper:8080 | Percentage of responses with status code 4xx | 99 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of responses with status code 2xx | 25 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of endpoints with content type application/json | 98 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of endpoints with content type application/yaml | 1 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of endpoints with method DELETE | 9 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of endpoints with method GET | 50 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of endpoints with method POST | 30 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of endpoints with method PUT | 9 % |
| Info | Informational | http://byteme-gatekeeper:8080 | Count of total endpoints | 62    |
| Info | Informational | http://byteme-gatekeeper:8080 | Percentage of slow responses | 2 % |







## Alerts

| Name | Risk Level | Number of Instances |
| --- | --- | --- |
| Cross-Origin-Resource-Policy Header Missing or Invalid | Low | 2 |
| A Client Error response code was returned by the server | Informational | 68 |
| Authentication Request Identified | Informational | 1 |
| Non-Storable Content | Informational | Systemic |




## Alert Detail



### [ Cross-Origin-Resource-Policy Header Missing or Invalid ](https://www.zaproxy.org/docs/alerts/90004/)



##### Low (Medium)

### Description

Cross-Origin-Resource-Policy header is an opt-in header designed to counter side-channels attacks like Spectre. Resource should be specifically set as shareable amongst different origins.

* URL: http://byteme-gatekeeper:8080/api/foods/10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/10`
  * Method: `GET`
  * Parameter: `Cross-Origin-Resource-Policy`
  * Attack: ``
  * Evidence: ``
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/openapi.yaml
  * Node Name: `http://byteme-gatekeeper:8080/openapi.yaml`
  * Method: `GET`
  * Parameter: `Cross-Origin-Resource-Policy`
  * Attack: ``
  * Evidence: ``
  * Other Info: ``


Instances: 2

### Solution

Ensure that the application/web server sets the Cross-Origin-Resource-Policy header appropriately, and that it sets the Cross-Origin-Resource-Policy header to 'same-origin' for all web pages.
'same-site' is considered as less secured and should be avoided.
If resources must be shared, set the header to 'cross-origin'.
If possible, ensure that the end user uses a standards-compliant and modern web browser that supports the Cross-Origin-Resource-Policy header (https://caniuse.com/mdn-http_headers_cross-origin-resource-policy).

### Reference


* [ https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Headers/Cross-Origin-Embedder-Policy ](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Headers/Cross-Origin-Embedder-Policy)


#### CWE Id: [ 693 ](https://cwe.mitre.org/data/definitions/693.html)


#### WASC Id: 14

#### Source ID: 3

### [ A Client Error response code was returned by the server ](https://www.zaproxy.org/docs/alerts/100000/)



##### Informational (High)

### Description

A response code of 409 was returned by the server.
This may indicate that the application is failing to handle unexpected input correctly.
Raised by the 'Alert on HTTP Response Code Error' script

* URL: http://byteme-gatekeeper:8080/api/cart/items/10
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/10`
  * Method: `DELETE`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/10/`
  * Method: `DELETE`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/10`
  * Method: `DELETE`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/10/`
  * Method: `DELETE`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10`
  * Method: `DELETE`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/`
  * Method: `DELETE`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080
  * Node Name: `http://byteme-gatekeeper:8080`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/
  * Node Name: `http://byteme-gatekeeper:8080/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/428252920952231823
  * Node Name: `http://byteme-gatekeeper:8080/428252920952231823`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api
  * Node Name: `http://byteme-gatekeeper:8080/api`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/
  * Node Name: `http://byteme-gatekeeper:8080/api/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/2739357922143728272
  * Node Name: `http://byteme-gatekeeper:8080/api/2739357922143728272`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth
  * Node Name: `http://byteme-gatekeeper:8080/api/auth`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/6796194857917175
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/6796194857917175`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/actuator/health
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/actuator/health`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart
  * Node Name: `http://byteme-gatekeeper:8080/api/cart`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/6081845044277809194
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/6081845044277809194`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items/
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items/1770536865314767389
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/1770536865314767389`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods%3FcategoryId=http%253A%252F%252Fwww.google.com%252F
  * Node Name: `http://byteme-gatekeeper:8080/api/foods (categoryId)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `400`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods%3FcategoryId=10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods (categoryId)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/10/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/8314611404653900960
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/8314611404653900960`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/search%3Fq=q&categoryId=http%253A%252F%252Fwww.google.com%252F
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/search (categoryId,q)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `400`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/search%3Fq=q&categoryId=10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/search (categoryId,q)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/search%3Fq=q%2522%257Ctype+%2525SYSTEMROOT%2525%255Cwin.ini&categoryId=10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/search (categoryId,q)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `429`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/search/
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/search/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders
  * Node Name: `http://byteme-gatekeeper:8080/api/orders`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders%3Fstatus=PENDING&orderType=DINE_IN&page=0&size=20
  * Node Name: `http://byteme-gatekeeper:8080/api/orders (orderType,page,size,status)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/4821771682575990777
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/4821771682575990777`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/4366761840744508062
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/4366761840744508062`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/openapi.yaml/
  * Node Name: `http://byteme-gatekeeper:8080/openapi.yaml/`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/register
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/register ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `400`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/register
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/register ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `409`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/register
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/register ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `429`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/register/
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/register/ ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/token
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `400`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/token
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/token
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `429`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/token/
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/token/ ()({email,password})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items ()({foodId,quantity})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items/
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/ ()({foodId,quantity})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods
  * Node Name: `http://byteme-gatekeeper:8080/api/foods ()({categoryId,name,description,price,imageUrl,stockQuantity,status})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/ ()({categoryId,name,description,price,imageUrl,stockQuantity,status})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders
  * Node Name: `http://byteme-gatekeeper:8080/api/orders ()({orderType,tableNumber,paymentMethod,note})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/ ()({orderType,tableNumber,paymentMethod,note})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/confirm
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/confirm`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/confirm/
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/confirm/`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/computeMetadata/v1/
  * Node Name: `http://byteme-gatekeeper:8080/computeMetadata/v1/ ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/latest/meta-data/
  * Node Name: `http://byteme-gatekeeper:8080/latest/meta-data/ ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/metadata/instance
  * Node Name: `http://byteme-gatekeeper:8080/metadata/instance ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/metadata/v1
  * Node Name: `http://byteme-gatekeeper:8080/metadata/v1 ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/opc/v1/instance/
  * Node Name: `http://byteme-gatekeeper:8080/opc/v1/instance/ ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/opc/v2/instance/
  * Node Name: `http://byteme-gatekeeper:8080/opc/v2/instance/ ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/openstack/latest/meta_data.json
  * Node Name: `http://byteme-gatekeeper:8080/openstack/latest/meta_data.json ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `404`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items/10
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/10 ()({quantity})`
  * Method: `PUT`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/cart/items/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/cart/items/10/ ()({quantity})`
  * Method: `PUT`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/10 ()({categoryId,name,description,price,imageUrl,stockQuantity,status})`
  * Method: `PUT`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods/10/
  * Node Name: `http://byteme-gatekeeper:8080/api/foods/10/ ()({categoryId,name,description,price,imageUrl,stockQuantity,status})`
  * Method: `PUT`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/status
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/status ()({status})`
  * Method: `PUT`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/orders/10/status/
  * Node Name: `http://byteme-gatekeeper:8080/api/orders/10/status/ ()({status})`
  * Method: `PUT`
  * Parameter: ``
  * Attack: ``
  * Evidence: `401`
  * Other Info: ``


Instances: 68

### Solution



### Reference



#### CWE Id: [ 388 ](https://cwe.mitre.org/data/definitions/388.html)


#### WASC Id: 20

#### Source ID: 4

### [ Authentication Request Identified ](https://www.zaproxy.org/docs/alerts/10111/)



##### Informational (Low)

### Description

The given request has been identified as an authentication request. The 'Other Info' field contains a set of key=value lines which identify any relevant fields. If the request is in a context which has an Authentication Method set to "Auto-Detect" then this rule will change the authentication to match the request identified.

* URL: http://byteme-gatekeeper:8080/api/auth/token
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: `email`
  * Attack: ``
  * Evidence: `password`
  * Other Info: `userParam=email
userValue=customer@example.com
passwordParam=password`


Instances: 1

### Solution

This is an informational alert rather than a vulnerability and so there is nothing to fix.

### Reference


* [ https://www.zaproxy.org/docs/desktop/addons/authentication-helper/auth-req-id/ ](https://www.zaproxy.org/docs/desktop/addons/authentication-helper/auth-req-id/)



#### Source ID: 3

### [ Non-Storable Content ](https://www.zaproxy.org/docs/alerts/10049/)



##### Informational (Medium)

### Description

The response contents are not storable by caching components such as proxy servers. If the response does not contain sensitive, personal or user-specific information, it may benefit from being stored and cached, to improve performance.

* URL: http://byteme-gatekeeper:8080/api/foods%3FcategoryId=10
  * Node Name: `http://byteme-gatekeeper:8080/api/foods (categoryId)`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `no-store`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/openapi.yaml
  * Node Name: `http://byteme-gatekeeper:8080/openapi.yaml`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `no-store`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/register
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/register ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `no-store`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/auth/token
  * Node Name: `http://byteme-gatekeeper:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `no-store`
  * Other Info: ``
* URL: http://byteme-gatekeeper:8080/api/foods
  * Node Name: `http://byteme-gatekeeper:8080/api/foods ()({categoryId,name,description,price,imageUrl,stockQuantity,status})`
  * Method: `POST`
  * Parameter: ``
  * Attack: ``
  * Evidence: `no-store`
  * Other Info: ``

Instances: Systemic


### Solution

The content may be marked as storable by ensuring that the following conditions are satisfied:
The request method must be understood by the cache and defined as being cacheable ("GET", "HEAD", and "POST" are currently defined as cacheable)
The response status code must be understood by the cache (one of the 1XX, 2XX, 3XX, 4XX, or 5XX response classes are generally understood)
The "no-store" cache directive must not appear in the request or response header fields
For caching by "shared" caches such as "proxy" caches, the "private" response directive must not appear in the response
For caching by "shared" caches such as "proxy" caches, the "Authorization" header field must not appear in the request, unless the response explicitly allows it (using one of the "must-revalidate", "public", or "s-maxage" Cache-Control response directives)
In addition to the conditions above, at least one of the following conditions must also be satisfied by the response:
It must contain an "Expires" header field
It must contain a "max-age" response directive
For "shared" caches such as "proxy" caches, it must contain a "s-maxage" response directive
It must contain a "Cache Control Extension" that allows it to be cached
It must have a status code that is defined as cacheable by default (200, 203, 204, 206, 300, 301, 404, 405, 410, 414, 501).

### Reference


* [ https://datatracker.ietf.org/doc/html/rfc7234 ](https://datatracker.ietf.org/doc/html/rfc7234)
* [ https://datatracker.ietf.org/doc/html/rfc7231 ](https://datatracker.ietf.org/doc/html/rfc7231)
* [ https://www.w3.org/Protocols/rfc2616/rfc2616-sec13.html ](https://www.w3.org/Protocols/rfc2616/rfc2616-sec13.html)


#### CWE Id: [ 524 ](https://cwe.mitre.org/data/definitions/524.html)


#### WASC Id: 13

#### Source ID: 3


