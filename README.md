CAULY Tracking Android SDK
=======================
 
 본 문서는  애드 네트워크 파트너 혹은 광고주가 SDK API를 통해 타게팅을 위한 정보를 제공 연동 규격을 정의합니다.

----------

| 문서 버전 | 작성 날짜 | 작성자 및 내용 | 
| ---------- | ----------- | ---------------- |
| 1.0.0 | 2015.10.09 | 권대화(neilkwon@fsn.co.kr) - 초안작성 |
| 1.0.1 | 2016.04.06 | 권대화(neilkwon@fsn.co.kr) - 업데이트 내역 |
| 1.0.2 | 2016.04.28 | 권대화(neilkwon@fsn.co.kr) - 업데이트 내역 |
| 1.0.3 | 2016.05.16 | 권대화(neilkwon@fsn.co.kr) - 업데이트 내역(Purchase / ContentView(Product) Event 추가) |
| 1.0.4 | 2016.06.27 | 권대화(neilkwon@fsn.co.kr) - Android version 2.3 대응 |
| 1.0.5 | 2016.06.29 | 권대화(neilkwon@fsn.co.kr) - ContentView Bug Fix / Install referrer 로직보완 |
| 1.0.5 | 2016.07.04 | 권대화(neilkwon@fsn.co.kr) - 정밀성을 위한 추가 정보 전송 |
| 1.0.6 | 2026.06.26 | - 음향효과 기능 추가 (과열 방지 설계 포함) |

### Table of contents
 - CAULY Tracking Android SDK
	- [연동 절차](#연동-절차)
	- [SDK 적용](#sdk-적용)
	- [음향효과 기능 (SoundEffectManager)](#음향효과-기능)
		- [Project Setting](#project-setting)
			- proguard
			- Initialize
		- [SDK 구조](#sdk-구조)
			- CaulyTrackerBuilder
			- CaulyTracker
		- [CaulyTrackerBuilder를 통한 초기화](#caulytrackerbuilder를-통한-초기화)
			- Sample
		- [Webview를 사용하는 Hybrid App 적용 가이드](#webview를-사용하는-hybrid-app-적용-가이드)
			- samlple
		- [Install Referrer Check](#install-referrer-check)
		- [Session](#session)
			- sample
		- [Event](#event)
			- [Custom Event](#custom-event)
				- name only sample
				- name / single param sample
			- [Defined Event](#defined-event)
				- Purchase
				- ContentView(Product)
	- [Cauly JS Inteface For WebView](#cauly-js-inteface-for-webview)
		- Inject javascript interface
			- sample
		- Get Platform String
			- sample
		- Get Google Advertising ID
			-sample


연동 절차
------------

1. 카울리 담당자 혹은 cauly@fsn.co.kr로 연락하여 트래킹 연동 광고주 파트너로 Track Code 발급을 요청하고 수신 합니다.
2. SDK 적용법을 참고하여 구현하고 검증합니다.
3. 카울리 담당자에게 SDK가 적용된 APK 파일을 전달 후 검증을 진행합니다.
검증 완료 후 배포 합니다. 

SDK 적용
------------
### 대상 OS 버전
Android 2.3 이상

### Project Setting
#### proguard
Proguard 적용시에는 SDK에 적용되지 않도록 아래 설정을 추가
```
-keep class com.fsn.cauly.tracker.** { *; }
```

#### Initialize
AndroidManifest.xml 내에 meta data 태그로 발급받은 track code를 입력합니다. 
예시의 '[CAULY_TRACK_CODE]'부분을 변경합니다. ( [] 기호는 불필요 )
```xml
<application
...
 <meta-data
	android:name="cauly_track_code"
	android:value="[CAULY_TRACK_CODE]" />

...
</application>
```

### SDK 구조
#### CaulyTrackerBuilder
기본적인 설정 정보와 함께 CaulyTracker instance를 초기화합니다.
<br>
![CaulyTracker class](misc/CaulyTrackerBuilder.png)


#### CaulyTracker
Event를 Tracking 할 수 있는 method들을 제공합니다.
<br>
![CaulyTracker class](misc/CaulyTracker.png)


### CaulyTrackerBuilder를 통한 초기화
| Method | mandatory | Description |
| --------- | ------------- | ------------- |
| setUserId | optional | 각 서비스를 사용하는 사용자의 고유 ID |
| setAge | optional | 사용자의 연령<br>연령 정보를 추가하면 더욱 세밀한 분석이 가능합니다.|
| setGender | optional | 사용자의 성별<br>성별 정보를 추가하면 더욱 세밀한 분석이 가능합니다. |
| setLogLevel | optional | 로그 출력 level<br>default : Info
| build | mandatory | tracker instance를 생성 |

#### Sample
```java
CaulyTrackerBuilder caulyTrackerBuilder = new CaulyTrackerBuilder(getApplicationContext());

caulyTracker = caulyTrackerBuilder.setUserId("customer_id_0922451")
				.setAge("25")
				.setGender(TrackerConst.FEMALE)
				.setLogLevel(LogLevel.Debug)
				.build();
```

userId, Age, Gender등의 정보는 Builder 로 초기화한 이후 CaulyTracker instance를 통해서도 변경가능합니다.

```java
try {
	CaulyTrackerBuilder.getTrackerInstance().setUserId("user_001");
	...
	
	CaulyTrackerBuilder.getTrackerInstance().setAge("20");
	...
	CaulyTrackerBuilder.getTrackerInstance().setGender(TrackerConst.FEMALE);
	...
} catch (CaulyException e) {
	// CaulyTracker Instance not initialized.
}
```

----------
### Webview를 사용하는 Hybrid App 적용 가이드
CaulyTracker Web SDK ( javascript version ) 을 사용는 Hybrid의 앱의 경우 App/Web의 더욱 정교한 Tracking 기능을 사용하고자 할 경우에는 [<i class="icon-file"></i> Cauly JS Inteface For WebView](#CaulyJSIntefaceForWebView) section을 참조해주세요.
 
#### samlple
```java
Webview web = new WebView(getApplicationContext());
web.addJavascriptInterface(new CaulyJsInterface(web),CaulyJsInterface.CAULY_JS_INTERFACE_NAME);
```

UIWebView를 사용하는 Hybrid App이 아닌 일반 브라우저에서 접근가능한 Web의 경우에는 해당 메시지를 호출하지않도록 조치를 해주어야 합니다.


------------------

### Install Referrer Check
앱 인스톨 시점에 설치 정보를 전송합니다.
Install Referer를 사용하는 방법은 아래의 2가지 형태가 있습니다. ( 하나의 방식만 구현)
 
- XML - CaulyTracker를 단독 Install referrer receiver 사용할때
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.neilkwon.fsntrackertester"
    android:versionCode="1"
    android:versionName="1.0" >

    <uses-sdk
        android:minSdkVersion="8"
        android:targetSdkVersion="21" />
    <uses-permission android:name="android.permission.INTERNET"/>

    <application
        android:allowBackup="true"
        android:icon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:theme="@style/AppTheme" >
        <activity
            android:name=".MainActivity"
            android:label="@string/app_name" >
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />

                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <receiver android:name="com.fsn.cauly.tracker.InstallReceiver">
            <intent-filter>
                <action android:name="com.android.vending.INSTALL_REFERRER"/>
            </intent-filter>
        </receiver>

        <meta-data
            android:name="cauly_track_code"
            android:value="NEIL_TEST_CODE" />

    </application>

</manifest>
```

Source - 다수의 Install referrer receiver를 사용할 때
- INSTALL_REFERRER broadcast receiver로 등록된 Class 에서 아래와 같이 추가.

```java
import com.fsn.cauly.tracker.InstallReceiver;

public class OtherInstallReceiver extends BroadcastReceiver {

	public OtherInstallReceiver() {

	}

	@Override
	public void onReceive(Context context, Intent intent) {
		if (intent.getAction().equals("com.android.vending.INSTALL_REFERRER")) {
			String referrerStr = intent.getStringExtra("referrer");
			if (referrerStr != null) {
				try {

					//Cauly Install check
					// 간단한 설치 정보만 전송
					InstallReceiver installReceiver = new InstallReceiver();
					installReceiver.onReceive(context, intent);

					// Other tracker 1 - 타사SDK
					InstallReceiverEtc1  installReceiverEtc1 = new InstallReceiverEtc1();
					installReceiverEtc1.onReceive(context, intent);

					// Other tracker 2 - 타사SDK
					InstallReceiverEtc2 installReceiverEtc2 = new InstallReceiverEtc2();
					installReceiverEtc2.onReceive(context, intent);

				} catch (Exception e) {

				}
			}
		}
	}

}

```




------------------

### Session
Tracking을 시작하는 시점과 종료하는 시점에 호출. CaulyTrackerBuilder를 통해 tracker instance를 초기화 하는 단계에서 ‘start’를 호출하는 것이 권장됩니다.

#### sample
startSession
```java
@Override
protected void onCreate(Bundle savedInstanceState) {
	super.onCreate(savedInstanceState);
	setContentView(R.layout.activity_main);

	CaulyTrackerBuilder caulyTrackerBuilder = new CaulyTrackerBuilder(getApplicationContext());

	CaulyTracker caulyTracker = caulyTrackerBuilder.setUserId("customer_id_0922451")
			.setAge("25")
			.setGender(TrackerConst.FEMALE)
			.setLogLevel(LogLevel.Debug)
			.build();
	caulyTracker.startSession();
}
```
또는  Android Activity LifeCycle 중 Activity가 Active 상태가 될때 Callback을 받는 overrided method중에 한 곳에 작성합니다.

```java
@Override
protected void onResume() {
	super.onResume();
	try {
		CaulyTrackerBuilder.getTrackerInstance().startSession();
	} catch (CaulyException e) {
		e.printStackTrace();
	}
}
```

close
```java
@Override
protected void onDestroy() {
	super.onDestroy();
	try {
		CaulyTrackerBuilder.getTrackerInstance().closeSession();
	} catch (Exception e) {
		e.printStackTrace();
	}
}
```


### Event
사용자 또는 System에서 발생하는 Event를 Tracking 합니다.

#### Custom Event
| Parameter | Required | Description |
|-----------|----------|-------------|
| event_name | mandatory | 트래킹할 이벤트명 |
| event_param | optional | 세부 정보 등 이벤트에 추가적으로 기입할 값 |


##### name only sample
```java
caulyTracker.trackEvent("event1_nameonly");
```
##### name / single param sample
```java
caulyTracker.trackEvent("event2_string", "test");
```

#### Defined Event
자주 사용되거나 또는 중요하다 판단되는 Event에 대한 선정의된 Event입니다.

##### Purchase
구매 또는 지불이 발생하였을때 호출

| Parameter | Type |Required | Default | Description |
| --------- | ---- | ------- | ------- | ----------- |
| order_id | String | mandatory | - | Order ID |
| order_price | String | mandatory | - | 발생한 전체 금액 |
| purchase_type | String | optional | - | 구매의 성격<br>eg)재구매 : RE-PURCHASE |
| product_infos | List<Product> | mandatory | - | 구매된 상품의 상세 정보 목록<br>최소 1개 이상 상품이 등록되어야 합니다. |
| currency_code | String | optional | KRW | 통화 코드 |

```java
CaulyTrackerPurchaseEvent purchaseEvent = new CaulyTrackerPurchaseEvent();

String productId = "p_0344411";
String productPrice = "20000";
String productQuantity = "3";
Product product = new Product(productId, productPrice, productQuantity);

String productId2 = "p_0344412";
String productPrice2 = "10000";
String productQuantity2 = "1";
Product product = new Product(productId2, productPrice2, productQuantity2);

purchaseEvent.setOrderId("order_20160430");
purchaseEvent.setOrderPrice("70000");
purchaseEvent.addProuduct(product);
purchaseEvent.addProuduct(product2);
purchaseEvent.setCurrencyCode(TrackerConst.CURRENCY_KRW);

CaulyTrackerBuilder.getTrackerInstance().trackEvent(purchaseEvent);
```

##### ContentView(Product)
Content(Product)에 대한 트래킹
상품의 상세한 정보가 포함된 이벤트입니다.

```java
final String itemId = "p20160510_test_1";
final String itemName = "[오늘의 특가] 카울리 반창고!";
final String itemImage = "https://www.cauly.net/images/logo_cauly_main.png";
final String itemUrl = "caulytrackertest://caulytracker.com/product?item_id=p20160510_test_1";
final String originalPrice = "24000";
final String salePrice = "18000";
final String category1 = "생활물품";
final String category2 = "구급";

final String category3 = "";
final String category4 = "";
final String category5 = "";
final String regDate = "";
final String updateDate = "";
final String expireDate = "";
final String stock = "10";
final String state = "available";
final String description = " 한번 사용하면 멈출 수 없는 쫄깃함 !";
final String extraImage = "";
final String locale = "KRW";


CaulyTrackerContentViewEvent caulyTrackerContentViewEvent = new CaulyTrackerContentViewEvent(
								itemId);

caulyTrackerContentViewEvent.setItemImage(itemImage);
caulyTrackerContentViewEvent.setItemName(itemName);
caulyTrackerContentViewEvent.setItemUrl(itemUrl);
caulyTrackerContentViewEvent.setOriginalPrice(originalPrice);
caulyTrackerContentViewEvent.setSalePrice(salePrice);
caulyTrackerContentViewEvent.setCategory1(category1);
caulyTrackerContentViewEvent.setCategory2(category2);

// Optional info.
CaulyTrackerContentViewEvent.ContentDetail detail = new CaulyTrackerContentViewEvent.ContentDetail();

detail.setCategory3(category3);
detail.setCategory4(category4);
detail.setCategory5(category5);
detail.setRegDate(regDate);
detail.setUpdateDate(updateDate);
detail.setExpireDate(expireDate);
detail.setStock(stock);
detail.setState(state);
detail.setDescription(description);
detail.setExtraImage(extraImage);
detail.setLocale(locale);

caulyTrackerContentViewEvent.setDetail(detail);

try {
	CaulyTrackerBuilder.getTrackerInstance().trackEvent(caulyTrackerContentViewEvent);
} catch (CaulyException e) {
	e.printStackTrace();
}

```
--------------

Cauly JS Inteface For WebView
-----------------------------
### Inject javascript interface
#### sample

```java
private WebView testWebview;

private final String TAG = "WEB";

@Override
protected void onCreate(Bundle savedInstanceState) {
	super.onCreate(savedInstanceState);
	setContentView(R.layout.activity_webview);

	testWebview = (WebView) findViewById(R.id.testWebview);

	testWebview.getSettings().setJavaScriptEnabled(true);
	testWebview.setWebChromeClient(new WebChromeClient() {
		@Override
		public boolean onJsAlert(final WebView view, final String url, final String message, JsResult result) {
			Log.d(TAG, "onJsAlert(!" + view + ", " + url + ", " + message + ", " + result + ")");
			Toast.makeText(getApplicationContext(), message, 3000).show();
			result.confirm();
			return true;
		}
	});
	testWebview.setWebViewClient(new WebViewClient());
	testWebview.clearCache(true);
	testWebview.loadUrl("http://[TESTURL]/test.html?t="+System.currentTimeMillis());
	testWebview.addJavascriptInterface(new CaulyJsInterface(testWebview),CaulyJsInterface.CAULY_JS_INTERFACE_NAME);

}

```

### Get Platform String
Native SDK의 platform (Android / iOS) 값을 얻습니다. 리턴값은 ‘Android’ 또는 ‘iOS’ 입니다.
#### sample
```javascript
if(window.caulyJSInterface.platform() == 'Android'){
...
}else if(window.caulyJSInterface.platform() == 'iOS'){
...
}
```
```html
<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<title>This is Cauly Web</title>

<script type="text/javascript">
	window.onload = function() {
		if (window.caulyJSInterface) {
			var platform = window.caulyJSInterface.platform();
			document.getElementById('platform').innerText = platform;
		}
	}
</script>
</head>
<body>
	<div id="platform"></div>
	<a href="javascript:location.reload();">Reload</a>
</body>
</html>
```


### Get Google Advertising ID
Android Play service에서 제공하는 Google Advertising ID를 얻습니다.
#### sample
테스트 웹페이지에 SDK를 통해 얻은 gaid를 출력합니다.
```html
<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<title>This is Cauly Web</title>

<script type="text/javascript">
	window.onload = function() {
		if (window.caulyJSInterface) {
			if(window.caulyJSInterface.platform() == "Android"){
				var gaid = window.caulyJSInterface.getAdId();
				document.getElementById('adid').innerText = gaid;
			}
		}
	}
</script>
</head>
<body>
	<div id="adid"></div>
	<a href="javascript:location.reload();">Reload</a>
</body>
</html>
```


---

## 음향효과 기능

`com.fsn.cauly.tracker.sound` 패키지는 짧은 효과음(클릭, 구매 완료 등)을 재생하되, **기기 과열을 방지**하도록 설계되었습니다.

### 과열 원인 및 해결 전략

| 원인 | 해결 방법 |
|------|----------|
| 매 재생마다 오디오 디코딩 (MediaPlayer) | `SoundPool`로 교체 — 사운드를 미리 한 번만 디코딩해 메모리에 보관 |
| 동시 스트림 무제한 | `maxStreams` 설정으로 동시 재생 수 제한 |
| 기기가 뜨거워도 계속 재생 | `ThermalMonitor`가 온도를 감지하면 자동으로 재생 일시 중단 |
| 같은 사운드 루프 재생 | `repeatCooldownMs` 쿨다운으로 연속 재생 차단 |
| 백그라운드에서 리소스 미해제 | `stop()` 호출 시 SoundPool 완전 해제 |

### 클래스 구조

```
SoundEffectConfig    — 최대 스트림 수, 과열 임계값, 쿨다운 설정
ThermalMonitor       — API 29+: PowerManager.ThermalStatusListener
                       API 28-: BatteryManager 온도 폴백 (38/42/46°C)
SoundEffectManager   — SoundPool 래퍼 + 위 두 클래스 통합
```

### 사용 예시

```java
// 1. 설정 빌드
SoundEffectConfig config = SoundEffectConfig.builder()
    .maxStreams(3)
    .thermalThreshold(SoundEffectConfig.ThermalThreshold.MODERATE)
    .repeatCooldownMs(150)
    .build();

// 2. 매니저 초기화 (onCreate)
SoundEffectManager mgr = new SoundEffectManager(context, config);
mgr.start();

// 3. 사운드 사전 로드 (한 번만)
int clickId = mgr.load(R.raw.click);

// 4. 재생 (과열 시 false 반환)
boolean played = mgr.play(clickId);

// 5. 해제 (onDestroy)
mgr.stop();
```

### ThermalThreshold 값

| 값 | 설명 |
|----|------|
| `LIGHT` | 경미한 발열부터 재생 중단 (가장 보수적) |
| `MODERATE` | 중간 발열부터 중단 **(기본값)** |
| `SEVERE` | 심각한 발열부터 중단 (가장 관대) |

### API 레벨 호환성

- **API 29+**: `PowerManager.OnThermalStatusChangedListener` 사용 (정확한 열 상태)
- **API 21-28**: `BatteryManager` 배터리 온도로 대체 (38°C / 42°C / 46°C 임계값)
- **API 21 미만**: `SoundPool` 레거시 생성자 사용

