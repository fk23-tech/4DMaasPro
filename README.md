# 4DMaasPro

4DMaasPro, 4/D sürekli işçiler için tahmini maaş hesabı yapan Android uygulamasıdır. Android Studio proje dosyaları bu deponun kökünde bulunur.

## Android Studio'da açma

GitHub'da **Code > Clone** ile depoyu bilgisayara alın; Android Studio'da **Open** seçip klonlanan `4DMaasPro` klasörünü açın. Asgari ücret verisi uygulamanın içinde `app/src/main/assets/asgari-ucret.json` dosyasında da bulunur.

## Görünüm

Ayarlar bölümünden Sistem, Açık veya Koyu temayı seçebilirsiniz. Tercih cihazınızda saklanır.

## Asgari ücret verisi

Uygulama ilk açıldığında paketteki JSON'u başlangıç verisi olarak kullanır. Sonra kökteki `asgari-ucret.json` dosyasını GitHub'dan kontrol eder ve varsa güncel tutarları cihaza kaydeder. İnternet yoksa uygulama içindeki veya cihazda kayıtlı son veriler kullanılmaya devam eder. Ayarlar bölümündeki **Şimdi Güncelle** düğmesiyle elle de güncellenebilir.

Uygulamanın çevrimiçi veri adresi:

`https://raw.githubusercontent.com/fk23-tech/4DMaasPro/main/asgari-ucret.json`

GitHub Actions, Çalışma ve Sosyal Güvenlik Bakanlığının resmî sayfasını her gün Türkiye saatiyle 08.17'de kontrol eder. Yeni yılın ücreti resmen yayımlandığında hem kökteki JSON'u hem uygulamadaki başlangıç JSON'unu günceller. Yeni ücret yayımlanmamışsa son bilinen veriler korunur. İş akışı **Actions** sekmesinden elle de başlatılabilir.

## JSON alanları

- `yil`: ücretin geçerli olduğu yıl
- `gecerlilikBaslangic`: dönemin başlangıç tarihi
- `asgariBrut`: aylık brüt asgari ücret
- `asgariNet`: aylık net asgari ücret
- `kaynak`: resmî kaynak adresi

Kaynak: [Çalışma ve Sosyal Güvenlik Bakanlığı](https://www.csgb.gov.tr/tr/poco-pages/asgari-ucret/)

Hesaplama tahminidir; kurum ve toplu iş sözleşmesi kurallarına göre farklılık gösterebilir.

