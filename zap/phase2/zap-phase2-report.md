# ZAP by Checkmarx Scanning Report

ZAP by [Checkmarx](https://checkmarx.com/).


## Summary of Alerts

| Risk Level | Number of Alerts |
| --- | --- |
| High | 1 |
| Medium | 1 |
| Low | 1 |
| Informational | 3 |




## Insights

| Level | Reason | Site | Description | Statistic |
| --- | --- | --- | --- | --- |
| Low | Warning |  | ZAP errors logged - see the zap.log file for details | 2    |
| Low | Warning |  | ZAP warnings logged - see the zap.log file for details | 12    |
| Info | Informational | http://127.0.0.1:8080 | Percentage of responses with status code 2xx | 10 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of responses with status code 4xx | 89 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with content type application/json | 76 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with content type application/yaml | 2 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with content type image/png | 5 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with content type text/css | 5 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with content type text/html | 2 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with content type text/javascript | 7 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with method DELETE | 7 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with method GET | 69 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with method POST | 15 % |
| Info | Informational | http://127.0.0.1:8080 | Percentage of endpoints with method PUT | 7 % |
| Info | Informational | http://127.0.0.1:8080 | Count of total endpoints | 39    |
| Info | Informational | http://127.0.0.1:8080 | Percentage of slow responses | 6 % |







## Alerts

| Name | Risk Level | Number of Instances |
| --- | --- | --- |
| Vulnerable JS Library | High | 1 |
| Content Security Policy (CSP) Header Not Set | Medium | 1 |
| Timestamp Disclosure - Unix | Low | Systemic |
| Authentication Request Identified | Informational | 1 |
| Modern Web Application | Informational | 1 |
| User Agent Fuzzer | Informational | Systemic |




## Alert Detail



### [ Vulnerable JS Library ](https://www.zaproxy.org/docs/alerts/10003/)



##### High (Medium)

### Description

The identified library appears to be vulnerable.

* URL: http://127.0.0.1:8080/swagger-ui/swagger-ui-bundle.js
  * Node Name: `http://127.0.0.1:8080/swagger-ui/swagger-ui-bundle.js`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `DOMPurify.version="3.3.2"`
  * Other Info: `The identified library DOMPurify, version 3.3.2 is vulnerable.
CVE-2026-66010
CVE-2026-75838
CVE-2026-41239
CVE-2026-65899
CVE-2026-41238
CVE-2026-65898
CVE-2026-109345
CVE-2026-65901
CVE-2026-65900
CVE-2026-65903
CVE-2026-65902
CVE-2026-41240
CVE-2026-49978
CVE-2026-49458
CVE-2026-116802
CVE-2026-49459
CVE-2026-116803
https://github.com/cure53/DOMPurify/security/advisories/GHSA-gvmj-g25r-r7wr
https://github.com/cure53/DOMPurify/security/advisories/GHSA-c2j3-45gr-mqc4
https://github.com/cure53/DOMPurify/pull/1672
https://github.com/cure53/DOMPurify/security/advisories/GHSA-39q2-94rc-95cp
https://github.com/cure53/DOMPurify/security/advisories/GHSA-r47g-fvhr-h676
https://github.com/cure53/DOMPurify/security/advisories/GHSA-h7mw-gpvr-xq4m
https://github.com/cure53/DOMPurify/security/advisories/GHSA-cmwh-pvxp-8882
https://github.com/cure53/DOMPurify/pull/1537
https://github.com/cure53/DOMPurify/pull/1636
https://github.com/cure53/DOMPurify/pull/1557
https://github.com/cure53/DOMPurify/security/advisories/GHSA-rp9w-3fw7-7cwq
https://github.com/cure53/DOMPurify/commit/b9b9d80f7e401771c2ccaef5f45def7eec8f27d7
https://github.com/cure53/DOMPurify/security/advisories/GHSA-mrv2-3pqr-j5jr
https://github.com/cure53/DOMPurify/security/advisories/GHSA-c6gr-qvv4-5v3f
https://github.com/cure53/DOMPurify/releases/tag/3.4.0
https://github.com/cure53/DOMPurify/releases/tag/3.4.16
https://github.com/cure53/DOMPurify/commit/3067f7746769
https://github.com/cure53/DOMPurify/releases/tag/3.4.17
https://github.com/cure53/DOMPurify/security/advisories/GHSA-vxr8-fq34-vvx9
https://github.com/cure53/DOMPurify/security/advisories/GHSA-v9jr-rg53-9pgp
https://github.com/cure53/DOMPurify/security/advisories/GHSA-x4vx-rjvf-j5p4
https://github.com/cure53/DOMPurify/security/advisories/GHSA-hpcv-96wg-7vj8
https://github.com/cure53/DOMPurify/security/advisories/GHSA-55q2-fjhq-7xh7
https://github.com/cure53/DOMPurify/security/advisories/GHSA-6688-9rhm-gjv2
https://github.com/cure53/DOMPurify/commit/a77a3e78b59f72fa4d1c83f22e121ad9cc7d3575
https://github.com/cure53/DOMPurify/releases/tag/3.4.12
https://github.com/cure53/DOMPurify/releases/tag/3.4.13
https://github.com/cure53/DOMPurify/commit/a9ca1e537422319a557a9a2aa61f003b23b4a197
https://github.com/cure53/DOMPurify/security/advisories/GHSA-crv5-9vww-q3g8
https://github.com/cure53/DOMPurify/security/advisories/GHSA-76mc-f452-cxcm
`


Instances: 1

### Solution

Upgrade to the latest version of the affected library.

### Reference


* [ https://owasp.org/Top10/2021/A06_2021-Vulnerable_and_Outdated_Components/ ](https://owasp.org/Top10/2021/A06_2021-Vulnerable_and_Outdated_Components/)


#### CWE Id: [ 1395 ](https://cwe.mitre.org/data/definitions/1395.html)


#### Source ID: 3

### [ Content Security Policy (CSP) Header Not Set ](https://www.zaproxy.org/docs/alerts/10038/)



##### Medium (High)

### Description

Content Security Policy (CSP) is an added layer of security that helps to detect and mitigate certain types of attacks, including Cross Site Scripting (XSS) and data injection attacks. These attacks are used for everything from data theft to site defacement or distribution of malware. CSP provides a set of standard HTTP headers that allow website owners to declare approved sources of content that browsers should be allowed to load on that page — covered types are JavaScript, CSS, HTML frames, fonts, images and embeddable objects such as Java applets, ActiveX, audio and video files.

* URL: http://127.0.0.1:8080/swagger-ui/index.html
  * Node Name: `http://127.0.0.1:8080/swagger-ui/index.html`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: ``
  * Other Info: ``


Instances: 1

### Solution

Ensure that your web server, application server, load balancer, etc. is configured to set the Content-Security-Policy header.

### Reference


* [ https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CSP ](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CSP)
* [ https://cheatsheetseries.owasp.org/cheatsheets/Content_Security_Policy_Cheat_Sheet.html ](https://cheatsheetseries.owasp.org/cheatsheets/Content_Security_Policy_Cheat_Sheet.html)
* [ https://www.w3.org/TR/CSP/ ](https://www.w3.org/TR/CSP/)
* [ https://w3c.github.io/webappsec-csp/ ](https://w3c.github.io/webappsec-csp/)
* [ https://web.dev/articles/csp ](https://web.dev/articles/csp)
* [ https://caniuse.com/#feat=contentsecuritypolicy ](https://caniuse.com/#feat=contentsecuritypolicy)
* [ https://content-security-policy.com/ ](https://content-security-policy.com/)


#### CWE Id: [ 693 ](https://cwe.mitre.org/data/definitions/693.html)


#### WASC Id: 15

#### Source ID: 3

### [ Timestamp Disclosure - Unix ](https://www.zaproxy.org/docs/alerts/10096/)



##### Low (Low)

### Description

A timestamp was disclosed by the application/web server. - Unix

* URL: http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js
  * Node Name: `http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `1518500249`
  * Other Info: `1518500249, which evaluates to: 2018-02-13 05:37:29.`
* URL: http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js
  * Node Name: `http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `1732584193`
  * Other Info: `1732584193, which evaluates to: 2024-11-26 01:23:13.`
* URL: http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js
  * Node Name: `http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `1750603025`
  * Other Info: `1750603025, which evaluates to: 2025-06-22 14:37:05.`
* URL: http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js
  * Node Name: `http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `1859775393`
  * Other Info: `1859775393, which evaluates to: 2028-12-07 04:16:33.`
* URL: http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js
  * Node Name: `http://127.0.0.1:8080/swagger-ui/swagger-ui-standalone-preset.js`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `1894007588`
  * Other Info: `1894007588, which evaluates to: 2030-01-07 09:13:08.`

Instances: Systemic


### Solution

Manually confirm that the timestamp data is not sensitive, and that the data cannot be aggregated to disclose exploitable patterns.

### Reference


* [ https://cwe.mitre.org/data/definitions/200.html ](https://cwe.mitre.org/data/definitions/200.html)


#### CWE Id: [ 497 ](https://cwe.mitre.org/data/definitions/497.html)


#### WASC Id: 13

#### Source ID: 3

### [ Authentication Request Identified ](https://www.zaproxy.org/docs/alerts/10111/)



##### Informational (Low)

### Description

The given request has been identified as an authentication request. The 'Other Info' field contains a set of key=value lines which identify any relevant fields. If the request is in a context which has an Authentication Method set to "Auto-Detect" then this rule will change the authentication to match the request identified.

* URL: http://127.0.0.1:8080/api/auth/token
  * Node Name: `http://127.0.0.1:8080/api/auth/token ()({email,password})`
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

### [ Modern Web Application ](https://www.zaproxy.org/docs/alerts/10109/)



##### Informational (Medium)

### Description

The application appears to be a modern web application. If you need to explore it automatically then the Client Spider may well be more effective than the standard one.

* URL: http://127.0.0.1:8080/swagger-ui/index.html
  * Node Name: `http://127.0.0.1:8080/swagger-ui/index.html`
  * Method: `GET`
  * Parameter: ``
  * Attack: ``
  * Evidence: `<script src="./swagger-ui-bundle.js" charset="UTF-8"> </script>`
  * Other Info: `No links have been found while there are scripts, which is an indication that this is a modern web application.`


Instances: 1

### Solution

This is an informational alert and so no changes are required.

### Reference




#### Source ID: 3

### [ User Agent Fuzzer ](https://www.zaproxy.org/docs/alerts/10104/)



##### Informational (Medium)

### Description

Check for differences in response based on fuzzed User Agent (eg. mobile sites, access as a Search Engine Crawler). Compares the response statuscode and the hashcode of the response body with the original response.

* URL: http://127.0.0.1:8080/api/auth/register
  * Node Name: `http://127.0.0.1:8080/api/auth/register ()({fullName,email,phone,password,confirmPassword})`
  * Method: `POST`
  * Parameter: `Header User-Agent`
  * Attack: `Mozilla/4.0 (compatible; MSIE 8.0; Windows NT 6.1)`
  * Evidence: ``
  * Other Info: ``
* URL: http://127.0.0.1:8080/api/auth/token
  * Node Name: `http://127.0.0.1:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: `Header User-Agent`
  * Attack: `Mozilla/4.0 (compatible; MSIE 7.0; Windows NT 6.0)`
  * Evidence: ``
  * Other Info: ``
* URL: http://127.0.0.1:8080/api/auth/token
  * Node Name: `http://127.0.0.1:8080/api/auth/token ()({email,password})`
  * Method: `POST`
  * Parameter: `Header User-Agent`
  * Attack: `Mozilla/4.0 (compatible; MSIE 8.0; Windows NT 6.1)`
  * Evidence: ``
  * Other Info: ``

Instances: Systemic


### Solution



### Reference


* [ https://owasp.org/www-project-web-security-testing-guide/ ](https://owasp.org/www-project-web-security-testing-guide/)



#### Source ID: 1


