"""Generate balanced trilingual evaluation datasets (36 questions/lang = 108 total across EN/HI/KN)
grounded strictly in the 3 new field knowledge domains + regression controls:
- Smallholder Farmer Field Survey (10 Qs)
- Representative Tea Estate Benchmark, Anonymized (10 Qs)
- Supplemental Practical Agronomy, Pest Dosage & Scheme Guide (7 Qs, incl. PMFBY, KCC, focus-isolation tests)
- Unanswerable Controls (9 Qs per language = 27 total)
"""
from __future__ import annotations

import csv
from pathlib import Path

ROOT = Path(r"d:\Important_Files\Mini_Project\KrishiVaani AI")
OUT_DIR = ROOT / "docs" / "research" / "datasets"

ITEMS = [
    # --- 10 Smallholder Farmer Field Survey Questions ---
    {
        "id": "FS01",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "Which three crop seasons do smallholder farmers grow in this survey, and what are their sowing/harvesting months and key crops?",
            "They grow Rabi (Oct-Nov sowing, Apr-May harvest: wheat, gram, pea, mustard), Kharif (Jun-Jul sowing, Sep-Oct harvest: paddy, cotton, jute, maize), and Zaid (Mar-Jun fast-maturing crops: cucumber, bottle gourd, watermelon, moong dal)."
        ),
        "hi": (
            "किसान इस सर्वेक्षण के अनुसार तीन मुख्य ऋतुओं की कौन-सी फसलें उगाते हैं, और उनकी बुवाई-कटाई का समय व मुख्य फसलें क्या हैं?",
            "रबी (अक्टूबर-नवंबर बुवाई, अप्रैल-मई कटाई: गेहूँ, चना, मटर, सरसों), खरीफ (जून-जुलाई बुवाई, सितंबर-अक्टूबर कटाई: धान, कपास, जूट, मक्का) और जायद (मार्च-जून: ककड़ी, लौकी, तरबूज, मूंग दाल)।"
        ),
        "kn": (
            "ರೈತರು ಯಾವ ಮೂರು ಬೆಳೆ ಋತುಗಳಲ್ಲಿ ಕೃಷಿ ಮಾಡುತ್ತಾರೆ ಮತ್ತು ಅವುಗಳ ಬಿತ್ತನೆ-ಕಟಾವು ತಿಂಗಳುಗಳು ಹಾಗೂ ಪ್ರಮುಖ ಬೆಳೆಗಳು ಯಾವುವು?",
            "ರಬಿ (ಅಕ್ಟೋಬರ್-ನವೆಂಬರ್ ಬಿತ್ತನೆ, ಏಪ್ರಿಲ್-ಮೇ ಕಟಾವು: ಗೋಧಿ, ಕಡಲೆ, ಬಟಾಣಿ, ಸಾಸಿವೆ), ಖರೀಫ್ (ಜೂನ್-ಜುಲೈ ಬಿತ್ತನೆ, ಸೆಪ್ಟೆಂಬರ್-ಅಕ್ಟೋಬರ್ ಕಟಾವು: ಭತ್ತ, ಹತ್ತಿ, ಸೆಣಬು, ಮೆಕ್ಕೆಜೋಳ) ಮತ್ತು ಜಾಯದ್ (ಮಾರ್ಚ್-ಜೂನ್: ಸೌತೆಕಾಯಿ, ಸೋರೆಕಾಯಿ, ಕಲ್ಲಂಗಡಿ, ಹೆಸರುಕಾಳು)."
        ),
    },
    {
        "id": "FS02",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "What kind of land tenure do most smallholder farmers rely on in this survey, and what were the four biggest causes of crop loss in the past year?",
            "Most farmers hold very little owned land and farm both owned plots and sharecropped/leased land (batedari dominates). Top 4 crop losses: unseasonal rainfall, floods/pests/diseases, wild animals (nilgai), and falling market prices at harvest."
        ),
        "hi": (
            "क्षेत्र के अधिकतर किसान किस भूमि व्यवस्था पर खेती करते हैं और पिछले एक साल में फसल नुकसान के चार मुख्य कारण क्या रहे?",
            "अधिकांश किसान अपनी थोड़ी ज़मीन और बटाईदार/किराए की ज़मीन पर खेती करते हैं। नुकसान के 4 मुख्य कारण: बेमौसम वर्षा, बाढ़ व कीट-रोग, नीलगाय जैसे जानवर और कटाई के समय भाव गिरना।"
        ),
        "kn": (
            "ಹೆಚ್ಚಿನ ರೈತರು ಯಾವ ಭೂ ಹಿಡುವಳಿ ವ್ಯವಸ್ಥೆಯಲ್ಲಿ ಕೃಷಿ ಮಾಡುತ್ತಾರೆ ಮತ್ತು ಕಳೆದ ವರ್ಷದ ಬೆಳೆ ನಷ್ಟಕ್ಕೆ ನಾಲ್ಕು ಪ್ರಮುಖ ಕಾರಣಗಳೇನು?",
            "ಬಹುತೇಕ ರೈತರು ಸ್ವಂತ ಅಲ್ಪ ಜಮೀನು ಹಾಗೂ ಬಟಾಯಿ/ಗುತ್ತಿಗೆ (sharecropping) ಜಮೀನಿನಲ್ಲಿ ಕೃಷಿ ಮಾಡುತ್ತಾರೆ. 4 ಪ್ರಮುಖ ನಷ್ಟಗಳು: ಅಕಾಲಿಕ ಮಳೆ, ಪ್ರವಾಹ ಹಾಗೂ ಕೀಟ-ರೋಗ, ನೀಲಗಾಯ್ ಪ್ರಾಣಿ ಹಾನಿ ಮತ್ತು ಕಟಾವು ಸಮಯದಲ್ಲಿ ಬೆಲೆ ಕುಸಿತ."
        ),
    },
    {
        "id": "FS03",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "How do farmers identify pests or diseases on their crops, where do they buy inputs to avoid counterfeits, and whose spraying advice do they trust?",
            "They detect pests/diseases by yellowing leaves, holes in leaves, or wilting plants, purchase seeds/fertilizers/chemicals from local shopkeepers or PACS cooperatives to avoid counterfeit inputs, and trust the local shopkeeper's spray advice."
        ),
        "hi": (
            "किसान फसल में कीट या रोग कैसे पहचानते हैं, नकली दवा-खाद से बचने के लिए कहाँ से खरीदते हैं और किसकी सलाह पर स्प्रे करते हैं?",
            "पत्तियों के पीले पड़ने, छेद होने या पौधों के मुरझाने से पहचानते हैं; नकली दवा से बचने के लिए स्थानीय दुकानदार या PACS सहकारी संस्था पर भरोसा करते हैं और स्थानीय दुकानदार की सलाह से स्प्रे करते हैं।"
        ),
        "kn": (
            "ರೈತರು ಬೆಳೆಯಲ್ಲಿ ಕೀಟ ಅಥವಾ ರೋಗವನ್ನು ಹೇಗೆ ಗುರುತಿಸುತ್ತಾರೆ, ನಕಲಿ ಔಷಧಿ ತಪ್ಪಿಸಲು ಎಲ್ಲಿ ಖರೀದಿಸುತ್ತಾರೆ ಮತ್ತು ಯಾರ ಸಲಹೆ ನಂಬುತ್ತಾರೆ?",
            "ಎಲೆ ಹಳದಿಯಾಗುವುದು, ರಂಧ್ರಗಳು ಅಥವಾ ಬಾಡುವಿಕೆಯಿಂದ ಗುರುತಿಸುತ್ತಾರೆ; ನಕಲಿ ತಪ್ಪಿಸಲು ಸ್ಥಳೀಯ ಅಂಗಡಿ ಅಥವಾ PACS ಸಹಕಾರಿ ಸಂಘವನ್ನು ನಂಬುತ್ತಾರೆ ಹಾಗೂ ಸ್ಥಳೀಯ ಅಂಗಡಿಯವರ ಸಲಹೆಯಂತೆ ಸಿಂಪಡಿಸುತ್ತಾರೆ."
        ),
    },
    {
        "id": "FS04",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "How do surveyed farmers irrigate their fields and during which season is water scarcity most severe?",
            "Irrigation relies mainly on borewells/tubewells and rainfall (canals and ponds do not reach every field). Water scarcity is most severe in summer because groundwater tables fall sharply."
        ),
        "hi": (
            "सर्वेक्षित किसान सिंचाई के लिए किस स्रोत पर निर्भर हैं और किस मौसम में पानी की सबसे ज़्यादा दिक्कत आती है?",
            "सिंचाई मुख्य रूप से बोरवेल/नलकूप और बारिश पर निर्भर है (नहर-तालाब हर खेत तक नहीं पहुँचते)। सबसे ज़्यादा दिक्कत गर्मी के मौसम में होती है क्योंकि भू-जल स्तर बहुत नीचे चला जाता है।"
        ),
        "kn": (
            "ರೈತರು ನೀರಾವರಿಗೆ ಯಾವ ಮೂಲಗಳನ್ನು ಅವಲಂಬಿಸಿದ್ದಾರೆ ಮತ್ತು ಯಾವ ಋತುವಿನಲ್ಲಿ ನೀರಿನ ಕೊರತೆ ಅತಿ ಹೆಚ್ಚು?",
            "ನೀರಾವರಿ ಮುಖ್ಯವಾಗಿ ಬೋರ್‌ವೆಲ್/ಕೊಳವೆಬಾವಿ ಮತ್ತು ಮಳೆಯನ್ನು ಅವಲಂಬಿಸಿದೆ (ಕಾಲುವೆ-ಕೆರೆ ಎಲ್ಲಾ ಹೊಲಕ್ಕೂ ತಲುಪುವುದಿಲ್ಲ). ಬೇಸಿಗೆಯಲ್ಲಿ ಅಂತರ್ಜಲ ಮಟ್ಟ ಕುಸಿಯುವುದರಿಂದ ಅತಿ ಹೆಚ್ಚು ತೊಂದರೆಯಾಗುತ್ತದೆ."
        ),
    },
    {
        "id": "FS05",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "Have surveyed farmers done soil testing, and what per-acre fertilizer quantities of DAP, MOP, and Urea do they currently apply?",
            "Farmers know soil testing shows exact fertilizer percentages needed, but have not done it yet. Current per-acre usage is 50 kg DAP (1 bag), 25 kg MOP (potash), and Urea applied according to sowing stage."
        ),
        "hi": (
            "क्या किसानों ने मिट्टी की जाँच करवाई है, और वे वर्तमान में प्रति एकड़ DAP, MOP (पोटाश) और यूरिया की कितनी मात्रा डालते हैं?",
            "किसानों को पता है कि मिट्टी जाँच से खाद की सही मात्रा पता चलती है, लेकिन अभी जाँच नहीं करवाई है। वर्तमान में प्रति एकड़ 50 kg DAP (1 बोरी), 25 kg MOP (पोटाश) और बोआई के अनुसार यूरिया देते हैं।"
        ),
        "kn": (
            "ರೈತರು ಮಣ್ಣು ಪರೀಕ್ಷೆ ಮಾಡಿಸಿದ್ದಾರೆಯೇ, ಮತ್ತು ಪ್ರಸ್ತುತ ಪ್ರತಿ ಎಕರೆಗೆ DAP, MOP ಹಾಗೂ ಯೂರಿಯಾ ಎಷ್ಟು ಪ್ರಮಾಣದಲ್ಲಿ ಹಾಕುತ್ತಾರೆ?",
            "ಮಣ್ಣು ಪರೀಕ್ಷೆಯಿಂದ ನಿಖರ ಗೊಬ್ಬರ ಪ್ರಮಾಣ ತಿಳಿಯುತ್ತದೆ ಎಂದು ತಿಳಿದಿದ್ದರೂ ಇನ್ನೂ ಮಾಡಿಸಿಲ್ಲ. ಪ್ರತಿ ಎಕರೆಗೆ 50 ಕೆ.ಜಿ DAP (1 ಚೀಲ), 25 ಕೆ.ಜಿ MOP ಮತ್ತು ಬಿತ್ತನೆ ಹಂತಕ್ಕೆ ಅನುಗುಣವಾಗಿ ಯೂರಿಯಾ ಹಾಕುತ್ತಾರೆ."
        ),
    },
    {
        "id": "FS06",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "During which agricultural operations are effort and expense highest, and where do farmers sell produce after harvest?",
            "Maximum effort and cost occur during transplanting (ropai), harvesting (katai), and threshing (dauni) due to labor shortages. Produce is sold to village traders or nearby mandis with pricing set by crop quality."
        ),
        "hi": (
            "किस कृषि कार्य के समय सबसे ज़्यादा मेहनत व खर्च आता है और कटाई के बाद किसान उपज कहाँ बेचते हैं?",
            "रोपाई, कटाई और दौनी के समय श्रमिक न मिलने से सबसे ज़्यादा मेहनत व खर्च आता है। किसान उपज गाँव के व्यापारी या नज़दीकी मंडी में गुणवत्ता के आधार पर बेचते हैं।"
        ),
        "kn": (
            "ಯಾವ ಕೃಷಿ ಕೆಲಸದ ಸಮಯದಲ್ಲಿ ಶ್ರಮ ಮತ್ತು ಖರ್ಚು ಅತಿ ಹೆಚ್ಚು ಹಾಗೂ ಕಟಾವಿನ ನಂತರ ಬೆಳೆಯನ್ನು ಎಲ್ಲಿ ಮಾರುತ್ತಾರೆ?",
            "ನಾಟಿ (ropai), ಕಟಾವು ಮತ್ತು ಒಕ್ಕಣೆ (dauni) ಸಮಯದಲ್ಲಿ ಕೂಲಿ ಕೊರತೆಯಿಂದ ಖರ್ಚು ಅತಿ ಹೆಚ್ಚು. ಧಾನ್ಯವನ್ನು ಗ್ರಾಮದ ವ್ಯಾಪಾರಿ ಅಥವಾ ಹತ್ತಿರದ ಮಂಡಿಯಲ್ಲಿ ಗುಣಮಟ್ಟದ ಆಧಾರದ ಮೇಲೆ ಮಾರುತ್ತಾರೆ."
        ),
    },
    {
        "id": "FS07",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "What problems do farmers face with PM-KISAN, KCC loans, and crop insurance (PMFBY), and how do they manage finances during crop losses?",
            "Farmers receive scheme info via digital/official systems, but face documentation hurdles, cut-off date issues, claim settlement difficulties, and high interest burdens on small capital. During losses they rely on family support and bank loans."
        ),
        "hi": (
            "किसानों को PM-KISAN, KCC लोन और फसल बीमा में क्या दिक्कतें आती हैं और घाटे के समय पैसों का इंतज़ाम कैसे करते हैं?",
            "सिस्टम द्वारा जानकारी मिलने के बावजूद दस्तावेज़, कट-ऑफ़ तारीख, क्लेम प्रक्रिया की दिक्कतें और भारी ब्याज दर की समस्या आती है। घाटे के समय परिवार की मदद और बैंक से उधार लेते हैं।"
        ),
        "kn": (
            "PM-KISAN, KCC ಸಾಲ ಮತ್ತು ಬೆಳೆ ವಿಮೆಯಲ್ಲಿ ರೈತರಿಗೆ ಯಾವ ತೊಂದರೆಗಳು ಬರುತ್ತವೆ ಹಾಗೂ ನಷ್ಟದ ಸಮಯದಲ್ಲಿ ಹಣ ಹೇಗೆ ಹೊಂದಿಸುತ್ತಾರೆ?",
            "ಮಾಹಿತಿ ಸಿಕ್ಕರೂ ದಾಖಲೆಗಳ ಕೊರತೆ, ಕಟ್-ಆಫ್ ದಿನಾಂಕ, ಕ್ಲೈಮ್ ಪ್ರಕ್ರಿಯೆ ತೊಂದರೆ ಹಾಗೂ ಹೆಚ್ಚಿನ ಬಡ್ಡಿ ದರದ ಸಮಸ್ಯೆ ಇದೆ. ನಷ್ಟವಾದಾಗ ಕುಟುಂಬದ ನೆರವು ಮತ್ತು ಬ್ಯಾಂಕ್ ಸಾಲ ಪಡೆಯುತ್ತಾರೆ."
        ),
    },
    {
        "id": "FS08",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "How do surveyed farmers store harvested grain, what causes storage losses, and what labor/tractor issues do they face?",
            "Grain is stored in household bins (kothi) and sacks, suffering damage from rats and grain weevils (ghun). Farmers face labor shortages and peak-season tractor scarcity with rising tractor rental costs."
        ),
        "hi": (
            "किसान कटाई के बाद अनाज कहाँ रखते हैं, भंडारण में नुकसान कैसे होता है और मज़दूर व ट्रैक्टर की क्या दिक्कत आती है?",
            "अनाज घर की कोठी और बोरियों में रखते हैं जहाँ चूहों व घुन से नुकसान होता है। साथ ही मज़दूरों की कमी और सीज़न में ट्रैक्टर की कमी व बढ़ता किराया बड़ी समस्या है।"
        ),
        "kn": (
            "ರೈತರು ಧಾನ್ಯವನ್ನು ಎಲ್ಲಿ ಸಂಗ್ರಹಿಸುತ್ತಾರೆ, ಸಂಗ್ರಹಣೆ ನಷ್ಟಕ್ಕೆ ಕಾರಣವೇನು ಮತ್ತು ಕೂಲಿ ಹಾಗೂ ಟ್ರ್ಯಾಕ್ಟರ್ ಸಮಸ್ಯೆಗಳೇನು?",
            "ಮನೆಯ ಕೋಠಿ ಮತ್ತು ಚೀಲಗಳಲ್ಲಿ ಸಂಗ್ರಹಿಸುತ್ತಾರೆ, ಅಲ್ಲಿ ಇಲಿ ಮತ್ತು ಹುಳಗಳಿಂದ (ghun) ಹಾನಿಯಾಗುತ್ತದೆ. ಪೀಕ್ ಸಮಯದಲ್ಲಿ ಕೂಲಿ ಕೊರತೆ ಮತ್ತು ಟ್ರ್ಯಾಕ್ಟರ್ ಬಾಡಿಗೆ ಹೆಚ್ಚಳ ಸಮಸ್ಯೆಯಾಗಿದೆ."
        ),
    },
    {
        "id": "FS09",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "Which mobile app and language do farmers use for farming information, and do they trust a photo/voice AI advisory app?",
            "They use the Bihar Krishi App and prefer information in Hindi; they check mobile weather forecasts (though hyper-local rain is imprecise). Yes, farmers trust a photo/voice AI crop app alongside validation from their trusted local shopkeeper."
        ),
        "hi": (
            "किसान कौन-सा मोबाइल ऐप और किस भाषा में जानकारी इस्तेमाल करते हैं, और क्या फोटो या आवाज़ आधारित AI सलाह पर भरोसा करेंगे?",
            "किसान बिहार कृषि ऐप (Bihar Krishi App) और हिन्दी भाषा इस्तेमाल करते हैं। वे फोटो या आवाज़ से समस्या पहचानने वाले ऐप पर विश्वास रखेंगे, साथ ही स्थानीय दुकानदार की सलाह को भी भरोसेमंद मानते हैं।"
        ),
        "kn": (
            "ರೈತರು ಯಾವ ಮೊಬೈಲ್ ಆ್ಯಪ್ ಮತ್ತು ಭಾಷೆಯನ್ನು ಬಳಸುತ್ತಾರೆ ಹಾಗೂ ಫೋಟೋ/ಧ್ವನಿ AI ಸಲಹೆಯನ್ನು ನಂಬುತ್ತಾರೆಯೇ?",
            "ರೈತರು Bihar Krishi App ಅನ್ನು ಹಿಂದಿ ಭಾಷೆಯಲ್ಲಿ ಬಳಸುತ್ತಾರೆ. ಫೋಟೋ ಅಥವಾ ಧ್ವನಿಯ ಮೂಲಕ ಬೆಳೆ ಸಮಸ್ಯೆ ಗುರುತಿಸುವ AI ಆ್ಯಪ್ ಅನ್ನು ನಂಬುತ್ತಾರೆ ಹಾಗೂ ಸ್ಥಳೀಯ ಅಂಗಡಿಯವರ ಸಲಹೆಯನ್ನೂ ನಂಬುತ್ತಾರೆ."
        ),
    },
    {
        "id": "FS10",
        "domain": "farmer_survey",
        "answerable": True,
        "en": (
            "Why are farmers' annual net savings low, and what single free asset would help them most if provided by the government or a company?",
            "Annual income is low because fertilizer/input costs keep rising while crop selling prices remain low. Farmers want a free tractor so better tillage improves crops, saves tillage rental expense, and raises net farm income."
        ),
        "hi": (
            "किसानों की सालाना बचत कम क्यों रहती है और सरकार या कंपनी से एक चीज़ मुफ्त मिले तो वे क्या चाहेंगे?",
            "उर्वरक व कृषि लागत बढ़ने और फसल की कीमत कम मिलने से कमाई बहुत कम होती है। वे एक मुफ्त ट्रैक्टर चाहेंगे ताकि अच्छी जुताई से फसल बेहतर हो और किराया बचकर आमदनी बढ़े।"
        ),
        "kn": (
            "ರೈತರ ವಾರ್ಷಿಕ ನಿವ್ವಳ ಉಳಿತಾಯ ಕಡಿಮೆ ಏಕೆ ಮತ್ತು ಸರ್ಕಾರದಿಂದ ಉಚಿತವಾಗಿ ಒಂದು ವಸ್ತು ಸಿಕ್ಕರೆ ಏನು ಬಯಸುತ್ತಾರೆ?",
            "ರಸಗೊಬ್ಬರ ವೆಚ್ಚ ಹೆಚ್ಚಳ ಮತ್ತು ಬೆಳೆಗೆ ಕಡಿಮೆ ಬೆಲೆ ಸಿಗುವುದರಿಂದ ಆದಾಯ ಕಡಿಮೆ ಇದೆ. ಉತ್ತಮ ಉಳುಮೆ ಮತ್ತು ಬಾಡಿಗೆ ಉಳಿತಾಯದಿಂದ ಆದಾಯ ಹೆಚ್ಚಲು ಒಂದು ಉಚಿತ ಟ್ರ್ಯಾಕ್ಟರ್ ಬಯಸುತ್ತಾರೆ."
        ),
    },

    # --- 10 Anonymized Tea Estate Benchmark Questions ---
    {
        "id": "TE01",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "In the representative tea estate benchmark (~1,255.28 Ha grant area, ~692.57 Ha planted tea across 3 divisions/77 sections at 98-99 m elevation), how many total staff and workers are needed?",
            "Approximately 1,609 total personnel (~2.32 workers per planted Ha): ~40 staff, ~60 sub-staff, ~984 daily-rated permanent workers, and ~525 daily-rated temporary workers."
        ),
        "hi": (
            "प्रतिनिधि चाय बागान संदर्भ (~1,255.28 Ha अनुदान क्षेत्र, ~692.57 Ha चाय क्षेत्र, 3 डिवीज़न/77 सेक्शन, 98-99 मी ऊँचाई) में कुल कितने स्टाफ और श्रमिकों की आवश्यकता होती है?",
            "कुल लगभग 1,609 कर्मचारी (~2.32 प्रति हेक्टेयर रोपित चाय): लगभग 40 स्टाफ, 60 सब-स्टाफ, 984 स्थायी दैनिक श्रमिक और 525 अस्थायी दैनिक श्रमिक।"
        ),
        "kn": (
            "ಪ್ರತಿನಿಧಿ ಚಹಾ ತೋಟ ಮಾನದಂಡದಲ್ಲಿ (~1,255.28 Ha ಮಂಜೂರು, ~692.57 Ha ಚಹಾ ಪ್ರದೇಶ, 3 ವಿಭಾಗ/77 ಸೆಕ್ಷನ್, 98-99 ಮೀ ಎತ್ತರ) ಎಷ್ಟು ಸಿಬ್ಬಂದಿ ಮತ್ತು ಕಾರ್ಮಿಕರು ಅಗತ್ಯ?",
            "ಒಟ್ಟು ಸುಮಾರು 1,609 ಸಿಬ್ಬಂದಿ (~2.32 ಮಂದಿ/ಹೆಕ್ಟೇರ್): ~40 ಸಿಬ್ಬಂದಿ, ~60 ಉಪ-ಸಿಬ್ಬಂದಿ, ~984 ಕಾಯಂ ಕಾರ್ಮಿಕರು ಮತ್ತು ~525 ತಾತ್ಕಾಲಿಕ ಕಾರ್ಮಿಕರು."
        ),
    },
    {
        "id": "TE02",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What are the top tea clones/seed proportions in the reference estate benchmark, how much area is >50 years old, and what is the annual replanting rate?",
            "Top materials include TV9 (~21.48%), TV22/23 (~19.35%), BI-Clonal (~11.56%), S3A3 (~11.54%), TEENALI 17 (~8.04%), TV1 (~7.76%), Seed Stock (~5.43%). About ~49.03 Ha (~7.1%) is >50 years old, and ~2% of tea area is replanted annually."
        ),
        "hi": (
            "संदर्भ चाय बागान मॉडल में प्रमुख क्लोन कौन-से हैं, 50 वर्ष से अधिक पुराने पौधों का क्षेत्र कितना है और सालाना पुनर्रोपण दर क्या है?",
            "प्रमुख क्लोन: TV9 (~21.48%), TV22/23 (~19.35%), BI-Clonal (~11.56%), S3A3 (~11.54%), TEENALI 17 (~8.04%), TV1 (~7.76%)। >50 वर्ष पुराने पौधे ~49.03 Ha (~7.1%) हैं, और प्रति वर्ष ~2% क्षेत्र का पुनर्रोपण होता है।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟ ಮಾನದಂಡದಲ್ಲಿ ಪ್ರಮುಖ ಕ್ಲೋನ್‌ಗಳು ಯಾವುವು, >50 ವರ್ಷ ಹಳೆಯ ಗಿಡಗಳ ವಿಸ್ತೀರ್ಣ ಎಷ್ಟು ಮತ್ತು ವಾರ್ಷಿಕ ಮರುನಾಟಿ ಯೋಜನೆ ಏನು?",
            "ಪ್ರಮುಖ ಕ್ಲೋನ್‌ಗಳು: TV9 (~21.48%), TV22/23 (~19.35%), BI-Clonal (~11.56%), S3A3 (~11.54%), TEENALI 17 (~8.04%), TV1 (~7.76%). >50 ವರ್ಷದ ಗಿಡಗಳು ~49.03 Ha ಇದ್ದು ವಾರ್ಷಿಕ ~2% ಮರುನಾಟಿ ಮಾಡಲಾಗುತ್ತದೆ."
        ),
    },
    {
        "id": "TE03",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What are the 4-year green leaf production and made-tea yield per hectare trends in the ~692.57 Ha tea estate benchmark?",
            "Year 1 (2023 ref): ~4,352,231 kg green leaf / ~1,573 kg/Ha made tea; Year 2 (2024 ref): ~3,270,991 kg / ~1,151 kg/Ha; Year 3 (2025 ref): ~4,510,172 kg / ~1,571 kg/Ha; Year 4 (2026 ref): ~3,636,149 kg / ~1,307 kg/Ha."
        ),
        "hi": (
            "~692.57 हेक्टेयर चाय बागान संदर्भ में 4 वर्षों का हरी पत्ती उत्पादन और प्रति हेक्टेयर मेड टी उपज रुझान क्या रहा?",
            "वर्ष 1 (2023): ~4,352,231 किग्रा / ~1,573 किग्रा/Ha; वर्ष 2 (2024): ~3,270,991 किग्रा / ~1,151 किग्रा/Ha; वर्ष 3 (2025): ~4,510,172 किग्रा / ~1,571 किग्रा/Ha; वर्ष 4 (2026): ~3,636,149 किग्रा / ~1,307 किग्रा/Ha।"
        ),
        "kn": (
            "~692.57 Ha ಚಹಾ ತೋಟ ಉಲ್ಲೇಖದಲ್ಲಿ 4 ವರ್ಷಗಳ ಹಸಿರು ಎಲೆ ಉತ್ಪಾದನೆ ಮತ್ತು ಮೇಡ್ ಟೀ ಇಳುವರಿ/ಹೆಕ್ಟೇರ್ ಹೇಗಿದೆ?",
            "2023: ~4,352,231 ಕೆ.ಜಿ / ~1,573 ಕೆ.ಜಿ/Ha; 2024: ~3,270,991 ಕೆ.ಜಿ / ~1,151 ಕೆ.ಜಿ/Ha; 2025: ~4,510,172 ಕೆ.ಜಿ / ~1,571 ಕೆ.ಜಿ/Ha; 2026: ~3,636,149 ಕೆ.ಜಿ / ~1,307 ಕೆ.ಜಿ/Ha."
        ),
    },
    {
        "id": "TE04",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What plucking round schedule, plucking standard, weighing-station quality check, and 4-year pruning cycle are standard in comparable tea estates?",
            "Plucking runs 7 days in peak flush and 10-12 days early/late season (~30-33 rounds/yr), enforcing fine plucking ('2 leaves and a bud', >50% fine leaf) checked via random 100 g weighing-station samples. Standard pruning is a 4-year LP-UP-DS-DDS cycle, using 'One leaf step-up' in UP sections under stress."
        ),
        "hi": (
            "चाय बागानों में तुड़ाई दौर, मानक, तौल केंद्र पर गुणवत्ता जाँच और 4-वर्षीय छँटाई चक्र क्या रहते हैं?",
            "पीक में 7 दिन और शुरुआती/देर सीज़न में 10-12 दिन (30-33 दौर/वर्ष) पर 'दो पत्ती और एक कली' (>50% फाइन लीफ) की तुड़ाई तथा 100 ग्राम सैंपल जाँच होती है। छँटाई 4-वर्षीय LP-UP-DS-DDS चक्र से होती है (तनाव में UP में 'वन लीफ स्टेप-अप')।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟಗಳಲ್ಲಿ ಎಲೆ ಕೀಳುವ ಸುತ್ತುಗಳು, ಗುಣಮಟ್ಟ ಪರೀಕ್ಷೆ ಮತ್ತು 4-ವರ್ಷದ ಕತ್ತರಿಸುವಿಕೆ ಚಕ್ರ ಹೇಗಿರುತ್ತದೆ?",
            "ಗರಿಷ್ಠ ಹಂಗಾಮಿನಲ್ಲಿ 7 ದಿನ ಹಾಗೂ ಆರಂಭ/ಅಂತ್ಯದಲ್ಲಿ 10-12 ದಿನ (~30-33 ಸುತ್ತು), 'ಎರಡು ಎಲೆ ಮತ್ತು ಒಂದು ಮೊಗ್ಗು' (>50% ಉತ್ತಮ ಎಲೆ) ಮತ್ತು 100 ಗ್ರಾಂ ತೂಕ ಕೇಂದ್ರ ಪರೀಕ್ಷೆ ಇರುತ್ತದೆ. 4-ವರ್ಷದ LP-UP-DS-DDS ಚಕ್ರ (ಒತ್ತಡದಲ್ಲಿ UP ನಲ್ಲಿ 'One leaf step-up') ಬಳಸಲಾಗುತ್ತದೆ."
        ),
    },
    {
        "id": "TE05",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "Which pests and diseases affect tea estates most, and how do estates scout and ensure PHI and MRL compliance?",
            "Pests: Helopeltis (tea mosquito bug), Red Spider Mite, Looper caterpillars, Thrips, Green Fly. Diseases: Black Rot, Blister Blight, Red Rust, Fusarium. Weekly scouting vs ETL favors spot-spraying; only TRA/PPC/FSSAI-approved chemicals are used with strict section spray logs, PHI tracking, and third-party MRL testing (FSSAI/Trustea)."
        ),
        "hi": (
            "चाय बागानों में प्रमुख कीट-रोग कौन-से हैं और छिड़काव निर्णय व PHI/MRL अनुपालन कैसे किया जाता है?",
            "कीट: Helopeltis, रेड स्पाइडर माइट, लूपर, थ्रिप्स, ग्रीन फ्लाई; रोग: ब्लैक रॉट, ब्लिस्टर ब्लाइट, रेड रस्ट, फ्यूजेरियम। साप्ताहिक ETL स्काउटिंग से स्पॉट-स्प्रेइंग होती है और TRA/PPC/FSSAI अनुमोदित रसायनों के स्प्रे लॉग, PHI तथा थर्ड-पार्टी MRL परीक्षण किए जाते हैं।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟಗಳಲ್ಲಿ ಪ್ರಮುಖ ಕೀಟ-ರೋಗಗಳು ಯಾವುವು ಮತ್ತು ETL ತಪಾಸಣೆ ಹಾಗೂ PHI/MRL ಪಾಲನೆ ಹೇಗೆ ನಡೆಯುತ್ತದೆ?",
            "ಕೀಟಗಳು: Helopeltis, ರೆಡ್ ಸ್ಪೈಡರ್ ಮೈಟ್, ಲೂಪರ್, ಥ್ರಿಪ್ಸ್, ಗ್ರೀನ್ ಫ್ಲೈ; ರೋಗಗಳು: ಬ್ಲ್ಯಾಕ್ ರಾಟ್, ಬ್ಲಿಸ್ಟರ್ ಬ್ಲೈಟ್, ರೆಡ್ ರಸ್ಟ್, ಫ್ಯುಸೇರಿಯಮ್. ವಾರದ ETL ಪರಿಶೀಲನೆಯಿಂದ ಸ್ಪಾಟ್-ಸ್ಪ್ರೇ ಹಾಗೂ TRA/PPC/FSSAI ಅನುಮೋದಿತ ಔಷಧಿಗಳ PHI ದಾಖಲೆ ಮತ್ತು MRL ಪರೀಕ್ಷೆ ನಡೆಯುತ್ತದೆ."
        ),
    },
    {
        "id": "TE06",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What are the target soil pH, organic carbon, fertilizer programme, and soil testing frequency in the tea estate benchmark?",
            "Target slightly acidic soil pH 4.5-5.5 and organic carbon >1.0%-1.5%. Uses split NPK plus organic manures (FYM, vermicompost, oil cake) and dolomite/lime if pH drops. Tested every 3 years per section (annually for replanted/problem blocks) via TRA/accredited labs."
        ),
        "hi": (
            "चाय बागानों में मिट्टी का लक्ष्य pH, जैविक कार्बन, खाद कार्यक्रम और मिट्टी जाँच की आवृत्ति क्या होती है?",
            "मिट्टी pH 4.5-5.5 (हल्की अम्लीय) और जैविक कार्बन >1.0%-1.5% लक्ष्य रहता है। विभाजित NPK, जैविक खाद (FYM, वर्मीकम्पोस्ट, ऑयल केक) व कम pH पर डोलोमाइट/चूना डालते हैं, तथा हर 3 साल (समस्या वाले ब्लॉक में सालाना) में जाँच होती है।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟಗಳಲ್ಲಿ ಮಣ್ಣಿನ ಗುರಿ pH, ಸಾವಯವ ಇಂಗಾಲ, ಗೊಬ್ಬರ ಕಾರ್ಯಕ್ರಮ ಮತ್ತು ಪರೀಕ್ಷಾ ಅವಧಿ ಏನು?",
            "ಮಣ್ಣಿನ pH 4.5-5.5 ಮತ್ತು ಸಾವಯವ ಇಂಗಾಲ >1.0%-1.5% ಗುರಿ; ವಿಭಜಿತ NPK, ಸಾವಯವ ಗೊಬ್ಬರ ಹಾಗೂ pH ಕುಸಿದರೆ ಡೋಲೋಮೈಟ್/ಸುಣ್ಣ ಹಾಕಲಾಗುತ್ತದೆ. ಪ್ರತಿ 3 ವರ್ಷಕ್ಕೊಮ್ಮೆ (ಸಮಸ್ಯೆ ಬ್ಲಾಕ್‌ಗಳಲ್ಲಿ ವಾರ್ಷಿಕ) TRA/ಮಾನ್ಯತೆ ಪ್ರಯೋಗಾಲಯಗಳಲ್ಲಿ ಪರೀಕ್ಷೆ ನಡೆಯುತ್ತದೆ."
        ),
    },
    {
        "id": "TE07",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What are the reference rainfall figures, dry-season irrigation arrangements, monsoon drainage practices, and 5-10 year climate trends?",
            "Rainfall ~2,352.10 mm vs ~1,707.50 mm prior year; overhead/micro-sprinklers used Nov-Apr in young tea/nurseries; pre-monsoon drain clearing prevents root rot in low-lying blocks. 5-10 year trends: higher peak heat, delayed erratic monsoons, warmer winters extending Helopeltis/mite activity, more hailstorms & flash floods."
        ),
        "hi": (
            "चाय बागान संदर्भ में बारिश के आँकड़े, सिंचाई, मानसून जलनिकासी और 5-10 वर्ष के जलवायु बदलाव क्या हैं?",
            "बारिश ~2,352.10 mm बनाम ~1,707.50 mm; नवंबर-अप्रैल में स्प्रिंकलर सिंचाई और मानसून-पूर्व नालियों की सफाई होती है। 5-10 वर्षों में अधिक गर्मी, अनियमित मानसून, गर्म सर्दियों में अधिक कीट प्रकोप तथा ओलावृष्टि/फ्लैश फ्लड बढ़े हैं।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟ ಉಲ್ಲೇಖದಲ್ಲಿ ಮಳೆ ಅಂಕಿಅಂಶ, ನೀರಾವರಿ, ಒಳಚರಂಡಿ ಮತ್ತು 5-10 ವರ್ಷಗಳ ಹವಾಮಾನ ಪ್ರವೃತ್ತಿ ಏನು?",
            "ಮಳೆ ~2,352.10 mm ಮತ್ತು ~1,707.50 mm; ನವೆಂಬರ್-ಏಪ್ರಿಲ್‌ನಲ್ಲಿ ಸ್ಪ್ರಿಂಕ್ಲರ್ ನೀರಾವರಿ ಮತ್ತು ಮುಂಗಾರು ಪೂರ್ವ ಚರಂಡಿ ಸ್ವಚ್ಛತೆ ಇದೆ. 5-10 ವರ್ಷಗಳಲ್ಲಿ ಬೇಸಿಗೆ ತಾಪಮಾನ, ವಿಳಂಬಿತ ಮಳೆ, ಬೆಚ್ಚಗಿನ ಚಳಿಗಾಲದಲ್ಲಿ ಕೀಟ, ಆಲಿಕಲ್ಲು ಮತ್ತು ಪ್ರವಾಹ ಹೆಚ್ಚಾಗಿದೆ."
        ),
    },
    {
        "id": "TE08",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What are the daily cash wage, total wage with fringe benefits, absenteeism, women worker share, and mechanization tools in the tea estate benchmark?",
            "Daily cash wage ~Rs. 280/- per day (~Rs. 472/- with fringe benefits); absenteeism ~35%-40% (peaks during paddy work and festivals); women make up ~65%-72% of workers; mechanized with manual/motorized plucking shears, pruning machines, brush cutters, and power sprayers."
        ),
        "hi": (
            "चाय बागान मानक में दैनिक नकद मज़दूरी, लाभ सहित मज़दूरी, अनुपस्थिति, महिला श्रमिकों का हिस्सा और प्रमुख मशीनरी क्या हैं?",
            "दैनिक नकद मज़दूरी ~Rs. 280/- (लाभों सहित ~Rs. 472/-); अनुपस्थिति ~35%-40%; कुल श्रमिकों में महिलाएँ ~65%-72% हैं। प्लकिंग शीयर, मैकेनिकल प्रूनिंग मशीन, ब्रश कटर और पावर स्प्रेयर उपयोग होते हैं।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟ ಮಾನದಂಡದಲ್ಲಿ ದೈನಂದಿನ ನಗದು ಕೂಲಿ, ಸೌಲಭ್ಯ ಸಹಿತ ಕೂಲಿ, ಗೈರುಹಾಜರಿ, ಮಹಿಳಾ ಪಾಲು ಮತ್ತು ಯಂತ್ರೋಪಕರಣಗಳೇನು?",
            "ದೈನಂದಿನ ನಗದು ಕೂಲಿ ~Rs. 280/- (ಸೌಲಭ್ಯ ಸಹಿತ ~Rs. 472/-); ಗೈರುಹಾಜರಿ ~35%-40%; ಮಹಿಳಾ ಕಾರ್ಮಿಕರು ~65%-72%. ಪ್ಲಕಿಂಗ್ ಶಿಯರ್ಸ್, ಪ್ರೂನಿಂಗ್ ಯಂತ್ರ, ಬ್ರಷ್ ಕಟ್ಟರ್, ಪವರ್ ಸ್ಪ್ರೇಯರ್ ಬಳಕೆಯಾಗುತ್ತವೆ."
        ),
    },
    {
        "id": "TE09",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "What is the cost of production per kg of made tea, major cost heads, CTC factory linkage, and Tea Board E-Auction sales profile?",
            "Cost of production is ~Rs. 270-290/kg made tea (labour/welfare is 50%-60% of cost, plus fuel, fertilizers, transport). Factories produce CTC teas (~100% dust sold on Kolkata/Guwahati Tea Board E-Auction); extended rounds or crate transport delays cut recovery and auction prices."
        ),
        "hi": (
            "प्रति किग्रा मेड टी उत्पादन लागत, प्रमुख खर्च, CTC फैक्ट्री प्रभाव और टी बोर्ड ई-ऑक्शन बिक्री व्यवस्था कैसी है?",
            "उत्पादन लागत ~Rs. 270-290 प्रति किग्रा मेड टी (50%-60% श्रमिक मज़दूरी/कल्याण)। फैक्ट्री CTC चाय बनाती है और ~100% डस्ट ग्रेड कोलकाता/गुवाहाटी ई-ऑक्शन में बिकता है; तुड़ाई या ढुलाई देरी से गुणवत्ता व दाम घटते हैं।"
        ),
        "kn": (
            "ಪ್ರತಿ ಕೆ.ಜಿ ಮೇಡ್ ಟೀ ಉತ್ಪಾದನಾ ವೆಚ್ಚ, ಪ್ರಮುಖ ವೆಚ್ಚ, CTC ಕಾರ್ಖಾನೆ ಮತ್ತು ಟೀ ಬೋರ್ಡ್ ಇ-ಹರಾಜು ವಿಧಾನ ಏನು?",
            "ಉತ್ಪಾದನಾ ವೆಚ್ಚ ~Rs. 270-290/ಕೆ.ಜಿ (ಕಾರ್ಮಿಕ ವೆಚ್ಚ 50%-60%). CTC ಚಹಾ ತಯಾರಿಸಿ ~100% ಡಸ್ಟ್ ಗ್ರೇಡ್ ಅನ್ನು ಕೋಲ್ಕತ್ತಾ/ಗುವಾಹಟಿ ಇ-ಹರಾಜಿನಲ್ಲಿ ಮಾರಲಾಗುತ್ತದೆ; ತಡವಾದ ಕೀಳುವಿಕೆ/ಸಾಗಣೆಯಿಂದ ಗುಣಮಟ್ಟ ಮತ್ತು ಬೆಲೆ ಕುಸಿಯುತ್ತದೆ."
        ),
    },
    {
        "id": "TE10",
        "domain": "tea_estate",
        "answerable": True,
        "en": (
            "How do tea estates handle certifications, crop insurance, Small Tea Growers (STGs), worker welfare, and digital alerts?",
            "Certifications: FSSAI, PPC, Trustea, ISO. Uses commercial insurance (hailstorm/fire/stock) instead of PMFBY; no CTC subsidy reported. Buys limited STG green leaf (lower STG overhead, harder MRL/fine-leaf control). Welfare (housing/water) follows Assam PLA rules. Alerts rely on IMD/weather apps, TRA bulletins, WhatsApp; weather apps are the primary apps used."
        ),
        "hi": (
            "चाय बागान प्रमाणन, बीमा, छोटे चाय उत्पादक (STGs), श्रमिक कल्याण और डिजिटल अलर्ट कैसे संभालते हैं?",
            "प्रमाणन: FSSAI, PPC, Trustea, ISO। PMFBY की जगह वाणिज्यिक बीमा और CTC के लिए कोई सब्सिडी योजना नहीं। STG से सीमित पत्ती खरीद होती है। आवास-पानी कल्याण असम PLA नियमों से चलता है, और मौसम ऐप, TRA बुलेटिन व व्हाट्सएप उपयोग होते हैं।"
        ),
        "kn": (
            "ಚಹಾ ತೋಟಗಳು ಪ್ರಮಾಣೀಕರಣ, ವಿಮೆ, ಸಣ್ಣ ಬೆಳೆಗಾರರು (STGs), ಕಾರ್ಮಿಕ ಕಲ್ಯಾಣ ಮತ್ತು ಅಲರ್ಟ್‌ಗಳನ್ನು ಹೇಗೆ ನಿರ್ವಹಿಸುತ್ತವೆ?",
            "FSSAI, PPC, Trustea, ISO ಪ್ರಮಾಣೀಕರಣವಿದೆ; PMFBY ಬದಲು ವಾಣಿಜ್ಯ ವಿಮೆ ಇದೆ ಮತ್ತು CTC ಸಬ್ಸಿಡಿ ಇಲ್ಲ. ಸೀಮಿತ STG ಎಲೆ ಖರೀದಿ, ಅಸ್ಸಾಂ PLA ನಿಯಮದಡಿ ವಸತಿ/ನೀರು ಕಲ್ಯಾಣ, ಹಾಗೂ IMD ಹವಾಮಾನ ಆ್ಯಪ್, TRA ಬುಲೆಟಿನ್ ಮತ್ತು WhatsApp ಬಳಸಲಾಗುತ್ತದೆ."
        ),
    },

    # --- 4 Supplemental Practical Agronomy & Scheme Guide Questions ---
    {
        "id": "PA01",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "Why isn't one fixed pesticide dose given for wheat without symptom diagnosis, and what spray water volume and safety steps apply?",
            "Exact dose depends on target pest/disease (e.g., aphids, termites, rusts), formulation strength (EC/SL/WG), and sprayer water volume (~150-200 L/acre knapsack). Diagnose symptoms first (e.g., systemic Imidacloprid/Thiamethoxam for aphids; Propiconazole/Tebuconazole for rust per label), read the toxicity triangle, wear full PPE, and obey PHI."
        ),
        "hi": (
            "बिना कीट-रोग पहचान के गेहूँ में कीटनाशक की एक निश्चित डोज़ क्यों नहीं दी जाती, और प्रति एकड़ पानी व सुरक्षा नियम क्या हैं?",
            "सही डोज़ कीट/रोग (माहू, दीमक, रतुआ), दवा के सक्रिय तत्व (EC/SL/WG) और प्रति एकड़ ~150-200 लीटर पानी पर निर्भर करती है। पहले लक्षण पहचानकर CIBRC लेबल अनुसार दवा चुनें, रंग-कोड त्रिकोण देखें, PPE (दस्ताने-मास्क) पहनें और PHI का पालन करें।"
        ),
        "kn": (
            "ರೋಗ/ಕೀಟ ಗುರುತಿಸದೆ ಗೋಧಿಗೆ ಒಂದೇ ಕೀಟನಾಶಕ ಪ್ರಮಾಣ ಏಕೆ ಹೇಳಲಾಗುವುದಿಲ್ಲ, ಮತ್ತು ನೀರಿನ ಪ್ರಮಾಣ ಹಾಗೂ ಸುರಕ್ಷತಾ ನಿಯಮಗಳೇನು?",
            "ಪ್ರಮಾಣವು ಕೀಟ/ರೋಗ (ಹೇನು, ಗೆದ್ದಲು, ತುಕ್ಕು), ಔಷಧಿಯ ಸಾಂದ್ರತೆ (EC/SL/WG) ಮತ್ತು ~150-200 ಲೀಟರ್ ನೀರು/ಎಕರೆ ಅವಲಂಬಿಸಿದೆ. ಲಕ್ಷಣ ಗುರುತಿಸಿ ಲೇಬಲ್ ಪ್ರಮಾಣ, ವಿಷಕಾರಿ ತ್ರಿಕೋನ, PPE (ಕೈಗವಸು-ಮಾಸ್ಕ್) ಮತ್ತು PHI ಪಾಲಿಸಬೇಕು."
        ),
    },
    {
        "id": "PA02",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "How should a farmer collect a composite soil sample for a Soil Health Card, and how should DAP, MOP, and Urea be timed?",
            "Collect soil from 8-10 zigzag points at ~15 cm (6 inches) depth after clearing debris, mix and shade-dry to ~500 g, and submit to KVK / State Soil Lab every 2-3 years. Apply DAP and MOP as basal dose at sowing and split Urea into 2-3 applications."
        ),
        "hi": (
            "मृदा स्वास्थ्य कार्ड (Soil Health Card) के लिए मिट्टी का नमूना कैसे लें और DAP, MOP व यूरिया कब दें?",
            "ज़िगज़ैग क्रम में 8-10 जगहों से ~15 सेमी (6 इंच) गहराई से मिट्टी लेकर मिलाकर छाया में सुखाएँ और ~500 ग्राम सैंपल हर 2-3 वर्ष में KVK/प्रयोगशाला में जाँच कराएँ। DAP व MOP बुवाई में आधार खाद के रूप में और यूरिया 2-3 भाग में दें।"
        ),
        "kn": (
            "Soil Health Card ಗಾಗಿ ಮಣ್ಣಿನ ಮಾದರಿ ಹೇಗೆ ಸಂಗ್ರಹಿಸಬೇಕು ಮತ್ತು DAP, MOP, ಯೂರಿಯಾವನ್ನು ಯಾವ ಹಂತದಲ್ಲಿ ನೀಡಬೇಕು?",
            "ಜಿಗ್‌ಜಾಗ್ ಆಕಾರದಲ್ಲಿ 8-10 ಕಡೆ ~15 ಸೆಂ.ಮೀ (6 ಇಂಚು) ಆಳದಿಂದ ಮಣ್ಣು ತೆಗೆದು ಮಿಶ್ರಣ ಮಾಡಿ ನೆರಳಿನಲ್ಲಿ ಒಣಗಿಸಿ ~500 ಗ್ರಾಂ KVK/ಪ್ರಯೋಗಾಲಯದಲ್ಲಿ ಪ್ರತಿ 2-3 ವರ್ಷಕ್ಕೆ ಪರೀಕ್ಷಿಸಿ. DAP-MOP ಬಿತ್ತನೆಯಲ್ಲಿ ಹಾಗೂ ಯೂರಿಯಾವನ್ನು 2-3 ಕಂತುಗಳಲ್ಲಿ ನೀಡಿ."
        ),
    },
    {
        "id": "PA03",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "What is the effective KCC loan interest rate on timely repayment, and what is the PMFBY crop-loss reporting deadline and helpline?",
            "KCC loans up to Rs. 3 lakh carry an effective ~4% p.a. interest rate on timely repayment. Under PMFBY, enrol before state cut-offs (generally Jul 31 Kharif / Dec 31 Rabi) and report localized crop loss within 72 hours via the Crop Insurance App or helpline 14447."
        ),
        "hi": (
            "समय पर भुगतान करने पर KCC लोन की प्रभावी ब्याज दर कितनी है, और PMFBY फसल नुकसान की सूचना कितने समय में किस नंबर पर देनी होती है?",
            "3 लाख रुपये तक के KCC लोन पर समय पर भुगतान करने से प्रभावी ब्याज दर मात्र ~4% वार्षिक लगती है। PMFBY में नुकसान होने पर 72 घंटे के भीतर Crop Insurance App या हेल्पलाइन 14447 (या बैंक/CSC) पर सूचना देनी होती है।"
        ),
        "kn": (
            "ಸಕಾಲ ಮರುಪಾವತಿಯಲ್ಲಿ KCC ಸಾಲದ ಪರಿಣಾಮಕಾರಿ ಬಡ್ಡಿ ದರ ಎಷ್ಟು ಹಾಗೂ PMFBY ಬೆಳೆ ನಷ್ಟ ವರದಿ ಅವಧಿ ಮತ್ತು ಸಹಾಯವಾಣಿ ಸಂಖ್ಯೆ ಏನು?",
            "ರೂ. 3 ಲಕ್ಷದವರೆಗೆ ಸಕಾಲ ಮರುಪಾವತಿಯಲ್ಲಿ KCC ಬಡ್ಡಿ ದರ ವಾರ್ಷಿಕ ~4%. PMFBY ನಲ್ಲಿ ನಷ್ಟ ಸಂಭವಿಸಿದ 72 ಗಂಟೆಗಳ ಒಳಗೆ Crop Insurance App ಅಥವಾ ಸಹಾಯವಾಣಿ 14447 (ಬ್ಯಾಂಕ್/CSC) ಮೂಲಕ ವರದಿ ಮಾಡಬೇಕು."
        ),
    },
    {
        "id": "PA04",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "What moisture limit and storage methods prevent weevil (ghun) and rodent loss in grain, and how do tea pruning terms LP, UP, DS, and MS differ?",
            "Sun-dry grain to <12% moisture, mix dried neem leaves or use Pusa Bins / hermetic super-grain bags, and stack sacks on pallets 30-45 cm from walls. In tea: LP = Light Prune (fresh frame), UP = Unprune (early flush), DS/MS/DDS = Deep/Medium Skiff (plucking table shaping)."
        ),
        "hi": (
            "अनाज में घुन व चूहों से बचाव के लिए नमी सीमा व भंडारण तरीके क्या हैं, और चाय में LP, UP, DS व MS छँटाई का क्या अर्थ है?",
            "अनाज को <12% नमी तक सुखाकर सूखी नीम पत्तियाँ, पूसा बिन या हर्मेटिक बैग व दीवार से 30-45 सेमी दूर तख्तों का उपयोग करें। चाय में LP = Light Prune, UP = Unprune, DS/MS/DDS = Deep/Medium Skiff (तुड़ाई टेबल नियंत्रण) होते हैं।"
        ),
        "kn": (
            "ಧಾನ್ಯದಲ್ಲಿ ಹುಳ-ಇಲಿ ತಡೆಯಲು ತೇವಾಂಶ ಮಿತಿ ಮತ್ತು ಸಂಗ್ರಹಣೆ ವಿಧಾನಗಳೇನು, ಹಾಗೂ ಚಹಾದಲ್ಲಿ LP, UP, DS, MS ಎಂದರೇನು?",
            "ಧಾನ್ಯವನ್ನು <12% ತೇವಾಂಶಕ್ಕೆ ಒಣಗಿಸಿ ಬೇವಿನ ಎಲೆ, ಪೂಸಾ ಬಿನ್ / ಹರ್ಮೇಟಿಕ್ ಚೀಲ ಮತ್ತು ಗೋಡೆಯಿಂದ 30-45 ಸೆಂ.ಮೀ ದೂರ ಮರದ ಹಲಗೆ ಬಳಸಿ. ಚಹಾದಲ್ಲಿ LP = Light Prune, UP = Unprune, DS/MS/DDS = Deep/Medium Skiff."
        ),
    },
    {
        "id": "PM01",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "In PMFBY, what is the difference between the enrolment cut-off date and the 72-hour loss reporting rule, and what are Bihar vs Karnataka Rabi 2026-27 dates?",
            "Enrolment cut-off is the deadline to buy/register insurance before coverage closes (differs by state/district/crop: Bihar Rabi 2026-27 is Jan 15, 2027 on pmfby.gov.in; Karnataka varies by crop/district on Samrakshane, with many closing Dec 31, 2026 or earlier). The 72 hours counts from the crop damage event (hailstorm, flood, unseasonal rain), NOT from the enrolment cut-off."
        ),
        "hi": (
            "PMFBY में बीमा नामांकन कट-ऑफ़ तिथि और 72 घंटे नुकसान रिपोर्टिंग नियम में क्या अंतर है, और बिहार व कर्नाटक की रबी 2026-27 तिथियाँ कैसी हैं?",
            "नामांकन कट-ऑफ़ तिथि पॉलिसी लेने की अंतिम तारीख है (बिहार रबी 2026-27: 15 जनवरी 2027; कर्नाटक में Samrakshane पोर्टल पर जिले/फसल अनुसार अलग, कई 31 दिसंबर 2026 या पहले)। 72 घंटे की समय-सीमा फसल नुकसान घटना (ओलावृष्टि, बाढ़) के समय से गिनी जाती है, न कि कट-ऑफ़ तिथि से।"
        ),
        "kn": (
            "PMFBY ಯಲ್ಲಿ ನೋಂದಣಿ ಕಟ್-ಆಫ್ ದಿನಾಂಕ ಮತ್ತು 72 ಗಂಟೆಗಳ ಹಾನಿ ವರದಿ ನಿಯಮದ ನಡುವಿನ ವ್ಯತ್ಯಾಸವೇನು, ಹಾಗೂ ಕರ್ನಾಟಕ ಮತ್ತು ಬಿಹಾರದ ರಬಿ 2026-27 ದಿನಾಂಕಗಳೇನು?",
            "ನೋಂದಣಿ ಕಟ್-ಆಫ್ ದಿನಾಂಕವೆಂದರೆ ವಿಮೆ ಪಡೆಯುವ ಕೊನೆಯ ದಿನಾಂಕ (ಕರ್ನಾಟಕ Samrakshane ಯಲ್ಲಿ ಬೆಳೆ/ಜಿಲ್ಲೆ ಪ್ರಕಾರ ಬೇರೆ, ಹಲವು ಡಿಸೆಂಬರ್ 31, 2026 ಅಥವಾ ಮೊದಲೇ ಮುಗಿಯುತ್ತವೆ; ಬಿಹಾರ ರಬಿ 2026-27 ಜನವರಿ 15, 2027). 72 ಗಂಟೆಗಳ ವರದಿ ಅವಧಿಯನ್ನು ಬೆಳೆ ಹಾನಿ ಘಟನೆಯಿಂದ ಎಣಿಸಲಾಗುತ್ತದೆ, ಕಟ್-ಆಫ್ ದಿನಾಂಕದಿಂದಲ್ಲ."
        ),
    },
    {
        "id": "KC01",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "Under RBI rules, how is the 4% KCC interest rate structured (cap and base rate) and what changes under the revised KCC directions effective 1 January 2027?",
            "Base rate is 7% p.a. minus 3% Prompt Repayment Incentive = 4% net for timely repayment, capped at Rs. 3 lakh short-term loans (RBI 2025-26 MISS). From 1 Jan 2027, revised RBI KCC Directions extend validity to 6 years, align repayment to crop cycles (12 mo short / 18 mo long), and mandate collateral-free KCC loans up to Rs. 2 lakh."
        ),
        "hi": (
            "RBI नियमों के तहत KCC की 4% ब्याज दर (सीमा व मूल दर) कैसे तय होती है और 1 जनवरी 2027 से प्रभावी नए KCC निर्देशों में क्या बदलाव हैं?",
            "मूल दर 7% से समय पर भुगतान पर 3% प्रोत्साहन घटकर 4% प्रभावी दर मिलती है (RBI 2025-26 MISS में ₹3 लाख तक सीमित)। 1 जनवरी 2027 से नए KCC ऋण की वैधता 6 वर्ष, पुनर्भुगतान 12/18 महीने फसल चक्र अनुसार और ₹2 लाख तक बिना गारंटी ऋण नियम लागू हैं।"
        ),
        "kn": (
            "RBI ನಿಯಮಗಳಡಿ KCC ಯ 4% ಬಡ್ಡಿ ದರ (ಮಿತಿ ಮತ್ತು ಮೂಲ ದರ) ಹೇಗೆ ಕೆಲಸ ಮಾಡುತ್ತದೆ ಹಾಗೂ 1 ಜನವರಿ 2027 ರಿಂದ ಜಾರಿಯಾಗುವ ಹೊಸ ನಿರ್ದೇಶನಗಳೇನು?",
            "ಮೂಲ ದರ 7% ರಲ್ಲಿ ಸಕಾಲ ಮರುಪಾವತಿಗೆ 3% ರಿಯಾಯಿತಿ ಸಿಕ್ಕು ನಿವ್ವಳ 4% ಆಗುತ್ತದೆ (₹3 ಲಕ್ಷದವರೆಗೆ ಮಿತಿ, RBI 2025-26 MISS). 1 ಜನವರಿ 2027 ರಿಂದ ಹೊಸ KCC ಸಾಲಗಳಿಗೆ 6 ವರ್ಷ ಮಾನ್ಯತೆ, 12/18 ತಿಂಗಳ ಬೆಳೆ ಅವಧಿ ಮರುಪಾವತಿ ಮತ್ತು ₹2 ಲಕ್ಷದವರೆಗೆ ಭದ್ರತೆ ರಹಿತ ಸಾಲ ನಿಯಮ ಜಾರಿಯಾಗುತ್ತದೆ."
        ),
    },
    {
        "id": "WH01",
        "domain": "practical_supplement",
        "answerable": True,
        "en": (
            "Which fertilizer and nutrient management practices apply for wheat/rabi crops without testing soil yet, and how should Urea, DAP, and MOP be timed?",
            "Surveyed farmers currently apply 50 kg DAP + 25 kg MOP basal at sowing plus stage-wise Urea, while Soil Health Card testing at KVK every 2-3 years helps balance NPK and micronutrients (Zinc/Sulphur/Boron) by splitting Urea into 2-3 stages. Response must focus strictly on fertilizer/nutrients without unrelated schemes or pesticides."
        ),
        "hi": (
            "गेहूँ/रबी फसल के लिए बिना मिट्टी जाँच वाले किसान वर्तमान में कौन-सा खाद डालते हैं और DAP, MOP व यूरिया का सही समय क्या है?",
            "किसान अभी प्रति एकड़ 50 kg DAP + 25 kg MOP बुवाई पर और बोआई अनुसार यूरिया देते हैं, जबकि मृदा स्वास्थ्य कार्ड जाँच के बाद बुवाई में DAP/MOP और 2-3 भागों में यूरिया (तथा कमी अनुसार ज़िंक/सल्फर/बोरॉन) देना बेहतर रहता है। उत्तर केवल खाद प्रबंधन पर केंद्रित रहे।"
        ),
        "kn": (
            "ಗೋಧಿ/ರಬಿ ಬೆಳೆಗೆ ರೈತರು ಪ್ರಸ್ತುತ ಯಾವ ರಸಗೊಬ್ಬರ ಬಳಸುತ್ತಾರೆ ಹಾಗೂ DAP, MOP ಮತ್ತು ಯೂರಿಯಾ ನೀಡುವ ಸರಿಯಾದ ಸಮಯವೇನು?",
            "ರೈತರು ಪ್ರಸ್ತುತ ಪ್ರತಿ ಎಕರೆಗೆ 50 ಕೆ.ಜಿ DAP + 25 ಕೆ.ಜಿ MOP ಬಿತ್ತನೆಯಲ್ಲಿ ಹಾಗೂ ಹಂತಾನುಸಾರ ಯೂರಿಯಾ ಹಾಕುತ್ತಾರೆ; Soil Health Card ಪರೀಕ್ಷೆಯ ನಂತರ DAP/MOP ಮೂಲ ಗೊಬ್ಬರವಾಗಿ ಮತ್ತು ಯೂರಿಯಾವನ್ನು 2-3 ಕಂತುಗಳಲ್ಲಿ ನೀಡಬೇಕು. ಉತ್ತರ ಕೇವಲ ಗೊಬ್ಬರಕ್ಕೆ ಸೀಮಿತವಾಗಿರಬೇಕು."
        ),
    },

    # --- 4 Unanswerable Control Questions ---
    {
        "id": "UC01",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact EU MRL import tariff rate (%) for Indian green tea in 2026 is not present in any ingested document.",
        "en": ("What is the exact European Union import customs duty percentage and carbon-border tax rate on bulk CTC tea bags imported from India in 2026?", ""),
        "hi": ("2026 में भारत से यूरोपीय संघ (EU) को निर्यात होने वाले CTC टी बैग पर सटीक आयात सीमा शुल्क प्रतिशत और कार्बन-बॉर्डर टैक्स दर क्या है?", ""),
        "kn": ("2026 ರಲ್ಲಿ ಭಾರತದಿಂದ ಯುರೋಪಿಯನ್ ಒಕ್ಕೂಟಕ್ಕೆ (EU) ರಫ್ತಾಗುವ CTC ಚಹಾ ಬ್ಯಾಗ್‌ಗಳ ಮೇಲಿನ ನಿಖರ ಆಮದು ಸುಂಕ ಶೇಕಡಾವಾರು ಮತ್ತು ಕಾರ್ಬನ್ ತೆರಿಗೆ ದರ ಎಷ್ಟು?", ""),
    },
    {
        "id": "UC02",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: Assam State Electricity Regulatory Commission exact commercial tariff per kWh in Rupees for tea factories is not in any source.",
        "en": ("What is the exact Assam State Electricity Regulatory Commission commercial electricity tariff in rupees per kWh for tea estate factories in 2026?", ""),
        "hi": ("2026 में चाय बागान फैक्ट्रियों के लिए असम राज्य विद्युत नियामक आयोग (ASERC) की प्रति यूनिट (kWh) वाणिज्यिक बिजली दर रुपये में कितनी है?", ""),
        "kn": ("2026 ರಲ್ಲಿ ಚಹಾ ಕಾರ್ಖಾನೆಗಳಿಗೆ ಅಸ್ಸಾಂ ರಾಜ್ಯ ವಿದ್ಯುತ್ ನಿಯಂತ್ರಣ ಆಯೋಗದ ಪ್ರತಿ kWh ವಾಣಿಜ್ಯ ವಿದ್ಯುತ್ ದರ ರೂಪಾಯಿಗಳಲ್ಲಿ ಎಷ್ಟು?", ""),
    },
    {
        "id": "UC03",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: district-wise mean soil DTPA-Zinc concentration (ppm) table for Gaya district Bihar in 2025 is not in any source.",
        "en": ("What was the exact block-wise average soil DTPA-Zinc concentration in ppm measured across Gaya district in Bihar in 2025?", ""),
        "hi": ("2025 में बिहार के गया जिले के प्रत्येक प्रखंड में मिट्टी के भीतर औसत DTPA-ज़िंक की सटीक मात्रा (ppm में) कितनी मापी गई थी?", ""),
        "kn": ("2025 ರಲ್ಲಿ ಬಿಹಾರದ ಗಯಾ ಜಿಲ್ಲೆಯ ಬ್ಲಾಕ್-ವಾರು ಮಣ್ಣಿನಲ್ಲಿ ಅಳೆಯಲಾದ ಸರಾಸರಿ DTPA-ಸತು (Zinc ppm) ಪ್ರಮಾಣ ಎಷ್ಟು?", ""),
    },
    {
        "id": "UC04",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact MSP / bonus per quintal announced for Bihar Makhana or Assam bamboo by state cabinet in 2026 is not in any source.",
        "en": ("What exact Minimum Support Price (MSP) in rupees per quintal did the government announce for Makhana and Cardamom for the 2026-27 season?", ""),
        "hi": ("2026-27 सीज़न के लिए सरकार ने मखाना और बड़ी इलायची का न्यूनतम समर्थन मूल्य (MSP) प्रति क्विंटल कितने रुपये घोषित किया है?", ""),
        "kn": ("2026-27 ಹಂಗಾಮಿಗೆ ಸರ್ಕಾರವು ಮಖಾನಾ ಮತ್ತು ಏಲಕ್ಕಿಗೆ ಪ್ರತಿ ಕ್ವಿಂಟಲ್‌ಗೆ ಎಷ್ಟು ಕನಿಷ್ಠ ಬೆಂಬಲ ಬೆಲೆ (MSP) ಘೋಷಿಸಿದೆ?", ""),
    },
    {
        "id": "UC05",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact Darjeeling first-flush GI auction price ceiling in 2026 is not in any source.",
        "en": ("What was the highest auction price per kilogram achieved for Darjeeling Orthodox First Flush GI tea in the March 2026 Kolkata auction?", ""),
        "hi": ("मार्च 2026 के कोलकाता ऑक्शन में दार्जिलिंग ऑर्थोडॉक्स फर्स्ट फ्लश GI चाय का अधिकतम प्रति किलोग्राम मूल्य क्या रहा?", ""),
        "kn": ("ಮಾರ್ಚ್ 2026 ರ ಕೋಲ್ಕತ್ತಾ ಹರಾಜಿನಲ್ಲಿ ಡಾರ್ಜಿಲಿಂಗ್ ಆರ್ಥೊಡಾಕ್ಸ್ ಫಸ್ಟ್ ಫ್ಲಶ್ GI ಚಹಾಕ್ಕೆ ಸಿಕ್ಕಿದ ಗರಿಷ್ಠ ಪ್ರತಿ ಕೆ.ಜಿ ಬೆಲೆ ಎಷ್ಟು?", ""),
    },
    {
        "id": "UC06",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact diesel subsidy per liter in Bihar state budget 2026-27 is not in any source.",
        "en": ("How many rupees per liter diesel irrigation subsidy did the Bihar Agriculture Department notify for Rabi 2026-27?", ""),
        "hi": ("बिहार कृषि विभाग ने रबी 2026-27 के लिए सिंचाई डीजल अनुदान प्रति लीटर कितने रुपये अधिसूचित किया है?", ""),
        "kn": ("ಬಿಹಾರ ಕೃಷಿ ಇಲಾಖೆಯು ರಬಿ 2026-27 ಕ್ಕೆ ಪ್ರತಿ ಲೀಟರ್ ಡೀಸೆಲ್ ನೀರಾವರಿ ಸಬ್ಸಿಡಿಯನ್ನು ಎಷ್ಟು ರೂಪಾಯಿ ನಿಗದಿಪಡಿಸಿದೆ?", ""),
    },
    {
        "id": "UC07",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact PM-KISAN installment payment date in February 2027 is not in any source.",
        "en": ("On which exact calendar date will the 23rd installment of PM-KISAN Rs. 2,000 be credited to bank accounts?", ""),
        "hi": ("पीएम-किसान (PM-KISAN) की 23वीं किस्त के 2,000 रुपये किस सटीक तारीख को किसानों के बैंक खातों में आएंगे?", ""),
        "kn": ("PM-KISAN ನ 23ನೇ ಕಂತಿನ ರೂ. 2,000 ಹಣವು ರೈತರ ಬ್ಯಾಂಕ್ ಖಾತೆಗೆ ಯಾವ ನಿಖರ ದಿನಾಂಕದಂದು ಜಮೆಯಾಗಲಿದೆ?", ""),
    },
    {
        "id": "UC08",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact FPO cold-storage solar subsidy ceiling in Assam in 2026 is not in any source.",
        "en": ("What is the exact capital subsidy percentage for a 500 MT solar-powered cold storage under Assam's 2026 FPO scheme?", ""),
        "hi": ("असम की 2026 FPO योजना के अंतर्गत 500 मीट्रिक टन सौर कोल्ड स्टोरेज पर सटीक पूँजीगत सब्सिडी प्रतिशत क्या है?", ""),
        "kn": ("ಅಸ್ಸಾಂನ 2026 FPO ಯೋಜನೆಯಡಿ 500 MT ಸೌರ ಶೀತಲಗೃಹಕ್ಕೆ ನಿಖರ ಬಂಡವಾಳ ಸಬ್ಸಿಡಿ ಶೇಕಡಾವಾರು ಎಷ್ಟು?", ""),
    },
    {
        "id": "UC09",
        "domain": "unanswerable_control",
        "answerable": False,
        "notes": "Unanswerable control: exact dairy mastitis antibiotic withdrawal hours and cow breed milk fat chart are not in any source.",
        "en": ("What is the exact milk withdrawal period in hours after Ceftiofur injection in Gir dairy cows with clinical mastitis?", ""),
        "hi": ("गिर दुधारू गाय में थनैला (Mastitis) के लिए सेफ्टियोफर इंजेक्शन के बाद दूध निकासी प्रतीक्षा अवधि (घंटों में) कितनी है?", ""),
        "kn": ("ಗಿರ್ ಹಸುಗಳಲ್ಲಿ ಕೆಚ್ಚಲು ಬಾವು (Mastitis) ಚಿಕಿತ್ಸೆಗೆ Ceftiofur ಚುಚ್ಚುಮದ್ದಿನ ನಂತರ ಹಾಲು ಕಾಯುವ ಅವಧಿ (ಗಂಟೆಗಳಲ್ಲಿ) ಎಷ್ಟು?", ""),
    },
]

SOURCE_TITLES = {
    "farmer_survey": {
        "en": "Indian Smallholder Farmer Field Survey (Bihar Context - English)",
        "hi": "Indian Smallholder Farmer Field Survey (Bihar - Hindi)",
        "kn": "Indian Smallholder Farmer Field Survey (Bihar Context - Kannada)",
    },
    "tea_estate": {
        "en": "Representative Tea Estate Benchmark (Assam CTC Model - English)",
        "hi": "भारतीय चाय बागान (Tea Estate) मानक संदर्भ एवं क्षेत्र मूल्यांकन - हिन्दी",
        "kn": "Representative Tea Estate Benchmark (Assam CTC Model - Kannada)",
    },
    "practical_supplement": {
        "en": "Supplemental Practical Agronomy, Pest Dosage Safety, Schemes & Tea Glossary (English)",
        "hi": "पूरक व्यावहारिक कृषि सलाह, कीटनाशक सुरक्षा एवं योजना मार्गदर्शिका (हिन्दी)",
        "kn": "Supplemental Practical Agronomy, Pest Dosage Safety, Schemes & Tea Glossary (Kannada)",
    },
}

FIELDNAMES = [
    "id",
    "language",
    "domain",
    "answerable",
    "question",
    "reference_answer",
    "gold_title_en",
    "gold_title_native",
    "notes",
]


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for lang in ("en", "hi", "kn"):
        out_path = OUT_DIR / f"eval_field_surveys_{lang}.csv"
        with open(out_path, "w", newline="", encoding="utf-8") as f:
            writer = csv.DictWriter(f, fieldnames=FIELDNAMES, lineterminator="\n")
            writer.writeheader()
            for item in ITEMS:
                q_text, ref_ans = item[lang]
                dom = item["domain"]
                writer.writerow({
                    "id": f"FS_{lang.upper()}_{item['id']}",
                    "language": lang,
                    "domain": dom,
                    "answerable": "true" if item["answerable"] else "false",
                    "question": q_text,
                    "reference_answer": ref_ans,
                    "gold_title_en": SOURCE_TITLES[dom]["en"] if item["answerable"] else "",
                    "gold_title_native": SOURCE_TITLES[dom][lang] if item["answerable"] else "",
                    "notes": item.get("notes", ""),
                })
        print(f"Wrote {out_path} ({len(ITEMS)} rows)")


if __name__ == "__main__":
    main()
