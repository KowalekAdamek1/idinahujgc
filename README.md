# GenCash 1.0.0 (Paper 1.21.4+, Java 21+)

Gracze z wersji 1.20 - 26.1.2: patrz `teksty/wersje-1.20-do-26.1.2.txt` (ViaVersion + ViaBackwards).

## Jak zrobić z tego .jar
- Komputer z JDK 21 i Mavenem: w tym folderze `mvn package` -> `target/GenCash-1.0.0.jar`
- Bez instalowania: wrzuć całą zawartość folderu (razem z `.github`) do repozytorium na GitHubie,
  zakładka Actions -> build -> pobierz artefakt "GenCash".
Jar wrzuć do `plugins/` i zrestartuj serwer.

## Pierwsze kroki
1. `op TwojNick`, potem `/gencash mapa` (buduje spawn "Skarbiec" i ustawia /spawn).
2. `/rangiadm nadaj <nick> admin`
3. Doładowania vPLN ze sklepu WWW (z konsoli): `portfeladm dodaj <nick> <kwota>` (gracz musiał już raz wejść).
4. Ceny, rangi, generatory i teksty: `config.yml`, potem `/gencash reload`.

## Gracz
/is (stworz, dom, ustawdom, zapros, akceptuj, wyrzuc, opusc, odwiedz, zamknij, info, top, usun)
/generatory, /sprzedaj, /portfel, /rangi, /kasa, /przelej, /topka, /dzienna, /podloz, /spawn, /pomoc
Generator: kucnij + PPM = ulepsz, kucnij + zniszcz = zabierz. Działa, gdy właściciel jest online.

## Admin / moderacja
/rangiadm, /portfeladm, /ekoadm, /genadm (daj, event, wyczysc), /gencash (reload, zapisz, mapa), /setspawn
/ban, /tempban, /unban, /kick, /mute, /unmute, /warn, /historia   (czas: 30m, 12h, 7d, 2w)

## Farmy, motyki, poziomy
/farmy, /motyki, /poziom; admin: /motykaadm <gracz> <3|5|7|9>, panel vPLN w /portfel.
`/dropadm motyka 3 szansa 0.15` (także kwota, cena, poziom).
Po aktualizacji: dopisz nowe sekcje do config.yml (lub usuń stary plik) i wpisz `/gencash mapa`.

## Zmiana dropów w grze
- `/dropadm lista`
- `/dropadm generator zelazo drop DIAMOND`
- `/dropadm generator zelazo wartosc 100` (tak samo: cena, czas)
- `/dropadm vpln farma-szansa 0.01` (generator-szansa, kwota, limit-dzienny)
- `/dropadm farma 5`

## Uprawnienia pod rangi (edytowalne w config.yml)
vip: wb, czapka, kit | svip: ec, nakarm | mvp: ulecz, autosprzedaz | legenda: latanie
helper: kick, mute, warn, historia | moderator: + ban, unban | admin: wszystko

## Uwagi
- Rangi działają bez LuckPerms (plugin nadaje uprawnienia sam).
- Plugin chroni świat wysp i świat spawnu z mapą. Opisy i regulamin: folder `teksty/`.
- Sprzedając rangi za prawdziwe pieniądze sprawdź zasady Mojang (Minecraft Usage Guidelines).
