// Luật tìm ảnh minh họa theo tiền tố SKU (dùng chung cli-pixabay.ts và cli-inbox.ts).
/** Luật theo tiền tố SKU (tiền tố dài nhất thắng): [tiền tố, từ tìm, các biểu thức thẻ BẮT BUỘC]. */
export const D = /dog|puppy/;
export const C = /cat|kitten/;
export const RULES: [string, string, RegExp[]][] = [
  // Đồ chơi
  ['TOY-BALL', 'dog ball toy', [/ball/]], ['TOY-ROPE', 'dog rope toy', [/rope/]], ['TOY-SQUEAKY', 'dog squeaky toy', [/toy/]], ['TOY-PLUSH', 'dog plush toy', [/toy|plush/]], ['TOY-FRISBEE', 'dog frisbee', [/frisbee/]],
  ['TOY-CAT-WAND', 'cat feather toy', [/feather|toy|wand/]], ['TOY-CAT-MOUSE', 'cat toy mouse', [/toy|mouse/]], ['TOY-CAT-TUNNEL', 'cat tunnel', [/tunnel/]], ['TOY-FEED', 'dog puzzle toy', [/puzzle|toy|feeder/]],
  ['TOY-SCRATCH', 'cat scratching post', [/scratch/]], ['TOY-CAT-LASER', 'cat playing toy', [C, /toy|play/]],
  // Vệ sinh, chăm sóc
  ['SH-DOG', 'dog bath shampoo', [/shampoo|bath/]], ['SH-CAT', 'cat bath', [/bath|shampoo/]], ['SH-ANTITICK', 'dog shampoo', [/shampoo|bath/]], ['CN-', 'pet grooming', [/groom/]], ['WIPE', 'pet wipes', [/wipe/]],
  ['EAR-CLEAN', 'dog ear', [/ear/]], ['EYE-CLEAN', 'dog eyes', [/eye/]], ['TOOTH', 'dog toothbrush', [/tooth/]], ['DEOD', 'dog grooming spray', [/groom|spray/]], ['LITTER', 'cat litter box', [/litter/]],
  ['POOP', 'dog poop bag', [/poop|waste|bag/]], ['PAD', 'puppy training pad', [/pad/]], ['BRUSH', 'dog brush grooming', [/brush|groom/]], ['NAIL', 'dog nail clipping', [/nail|claw/]],
  // Phụ kiện, quần áo
  ['VONG-CO', 'dog collar', [/collar/]], ['DAY-DAT', 'dog leash', [/leash/]], ['YEM-NGUC', 'dog harness', [/harness/]], ['BAT-AN', 'dog bowl', [/bowl/]], ['BINH-NUOC', 'pet water bottle', [/water|bottle/]],
  ['CHUONG', 'cat collar', [/collar|bell/]], ['THE-TEN', 'dog tag', [/tag/]], ['RO-MOM', 'dog muzzle', [/muzzle/]], ['AO-THUN', 'dog clothes', [/clothes|shirt|clothing|dress|sweater|costume/]], ['AO-LEN', 'cat clothes', [C, /clothes|sweater|costume|clothing/]],
  // Ổ nằm, vận chuyển
  ['OM-NEM', 'dog bed', [/bed/]], ['OM-HANG', 'cat bed', [/bed|cave/]], ['OM-BAT', 'cat basket bed', [/bed|basket/]], ['TUI-VC', 'cat carrier', [/carrier|bag/]], ['LONG-VC', 'pet carrier', [/carrier|crate|cage/]], ['BALO', 'pet carrier backpack', [/backpack|carrier/]],
  // Bánh thưởng
  ['SNK-JERKY', 'dog treats', [/treat|snack/]], ['SNK-BONE', 'dog chew bone', [/bone|chew/]], ['SNK-TRAIN', 'dog training treats', [/treat|train/]], ['SNK-CATNIP', 'cat treats biscuit', [/treat|biscuit|catnip|cat/]],
  ['SNK-FREEZEDRIED', 'dog treats salmon', [/treat|salmon|fish/]], ['CM-CREAMY', 'cat treats', [C, /treat|snack/]], ['MEO-CREAMY', 'cat treats', [C, /treat|snack/]], ['CM-CRUNCHY', 'cat treats', [C, /treat|snack/]],
  // Thức ăn có thương hiệu không có trong Open Pet Food Facts: ảnh minh họa theo loại, KHÔNG phải bao bì đúng hãng
  ['ANF-ORGANIC-PUPPY', 'puppy food', [/puppy/, /food|kibble/]], ['SH-PUPPY', 'puppy food', [/puppy/, /food|kibble/]], ['PED-PUPPY', 'puppy food', [/puppy/, /food|kibble/]], ['WK-PATE', 'wet cat food', [C, /food/]], ['WK-KITTEN', 'kitten food', [/kitten/, /food|kibble/]], ['PED-POUCH', 'wet dog food', [D, /food/]], ['MEO-POUCH', 'wet cat food', [C, /food/]], ['NEKKO', 'wet cat food', [C, /food/]],
  ['CM-ADULT', 'cat food kibble', [C, /food|kibble/]], ['KC-', 'cat food kibble', [C, /food|kibble/]], ['RC-INDOOR-CAT', 'cat food kibble', [C, /food|kibble/]], ['WK-', 'cat food kibble', [C, /food|kibble/]],
  ['ANF-', 'dog food kibble', [D, /food|kibble/]], ['GA-', 'dog food kibble', [D, /food|kibble/]], ['MG-', 'dog food kibble', [D, /food|kibble/]], ['PED-', 'dog food kibble', [D, /food|kibble/]], ['RC-', 'dog food kibble', [D, /food|kibble/]],
  ['RF-', 'dog food kibble', [D, /food|kibble/]], ['SH-', 'dog food kibble', [D, /food|kibble/]],
  // Thực phẩm chức năng, thuốc, vaccine (làm cuối)
  ['FS-MILK-DOG', 'puppy milk bottle', [/milk|bottle|puppy/]], ['FS-MILK-CAT', 'kitten bottle feeding', [/kitten|bottle|milk/]], ['FS-', 'dog supplement', [/supplement|vitamin|pill|capsule|tablet/]],
  ['TH-DEWORM', 'pet medicine tablet', [/pill|tablet|medicine|pharmacy/]], ['TH-EAR', 'dropper bottle', [/drop|dropper|bottle/]], ['TH-EYE', 'dropper bottle', [/drop|dropper|bottle/]], ['TH-TICK', 'flea tick treatment dog', [/flea|tick/]],
  ['TH-WOUND', 'antiseptic spray bottle', [/spray|antiseptic|bottle/]], ['VITA-PET', 'vitamins bottle', [/vitamin|supplement|bottle/]],
  ['VAC-FEL4', 'cat vaccination', [/vaccin|vet|cat/]], ['VAC-PUREVAX', 'cat vaccination', [/vaccin|vet|cat/]], ['VAC-RABIES-CAT', 'cat vaccination', [/vaccin|vet|cat/]], ['VAC-', 'dog vaccination', [/vaccin|vet|dog/]],
];
export const ruleOf = (sku: string) => RULES.filter(([p]) => sku.startsWith(p)).sort((a, b) => b[0].length - a[0].length)[0];
/** Làm cuối: thực phẩm chức năng, thuốc, vaccine. */
export const LAST = /^(FS-|TH-|VITA-|VAC-)/;

