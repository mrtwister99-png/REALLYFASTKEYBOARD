//! Maly vypocet vyrazu u kurzoru pro listu navrhu: + - * / (a znaky - x X :) a procenta (10%250 = 25), prednost operaci, zaporna cisla,
//! desetinna carka i tecka. Zadne eval: vlastni maly parser s omezenou delkou. Neplatny nebo neuplny vyraz,
//! samotne cislo, deleni nulou, datum, adresa nebo identifikator = zadna nabidka.

/// Kolik znaku pred kurzorem se nejvys bere v uvahu a jak dlouhy smi byt samotny vyraz.
const MAX_WINDOW: usize = 64;
const MAX_EXPR: usize = 40;
const MAX_DIGITS: usize = 15;

/// Nabidka vysledku: co ukazat, co vlozit za kurzor a klic vyrazu (pro overeni pri klepnuti).
#[derive(Debug, Clone, PartialEq)]
pub struct Offer {
    pub result: String,
    pub insert: String,
    pub key: String,
}

#[derive(Debug, Clone, Copy, PartialEq)]
enum Token {
    Num(f64),
    Plus,
    Minus,
    Times,
    Divide,
    /// `a % b` = a procent z b.
    Percent,
}

fn is_operator(c: char) -> bool {
    matches!(c, '+' | '-' | '\u{2212}' | '\u{2013}' | '*' | 'x' | 'X' | '\u{00D7}' | '/' | '\u{00F7}' | '%')
}

fn in_expression(c: char) -> bool {
    c.is_ascii_digit() || matches!(c, '.' | ',' | ' ' | '\u{00A0}') || is_operator(c)
}

fn tokens(expr: &[char]) -> Option<Vec<Token>> {
    let mut out = Vec::new();
    let mut i = 0;
    while i < expr.len() {
        let c = expr[i];
        if c == ' ' || c == '\u{00A0}' {
            i += 1;
            continue;
        }
        if c.is_ascii_digit() {
            let mut text = String::new();
            let mut digits = 0;
            while i < expr.len() && expr[i].is_ascii_digit() {
                text.push(expr[i]);
                digits += 1;
                i += 1;
            }
            if i < expr.len() && matches!(expr[i], '.' | ',') {
                i += 1;
                if i >= expr.len() || !expr[i].is_ascii_digit() {
                    return None;
                }
                text.push('.');
                while i < expr.len() && expr[i].is_ascii_digit() {
                    text.push(expr[i]);
                    digits += 1;
                    i += 1;
                }
                if i < expr.len() && matches!(expr[i], '.' | ',') {
                    return None;
                }
            }
            if digits > MAX_DIGITS {
                return None;
            }
            out.push(Token::Num(text.parse().ok()?));
            continue;
        }
        out.push(match c {
            '+' => Token::Plus,
            '-' | '\u{2212}' | '\u{2013}' => Token::Minus,
            '*' | 'x' | 'X' | '\u{00D7}' => Token::Times,
            '/' | '\u{00F7}' => Token::Divide,
            '%' => Token::Percent,
            _ => return None,
        });
        i += 1;
    }
    Some(out)
}

struct Parser<'a> {
    tokens: &'a [Token],
    pos: usize,
    /// Pocet pouzitych dvouclennych operaci (samotne cislo neni priklad).
    binary: usize,
}

impl Parser<'_> {
    fn peek(&self) -> Option<Token> {
        self.tokens.get(self.pos).copied()
    }

    fn sum(&mut self) -> Option<f64> {
        let mut value = self.product()?;
        while let Some(op @ (Token::Plus | Token::Minus)) = self.peek() {
            self.pos += 1;
            let right = self.product()?;
            self.binary += 1;
            value = if op == Token::Plus { value + right } else { value - right };
        }
        Some(value)
    }

    fn product(&mut self) -> Option<f64> {
        let mut value = self.signed(0)?;
        while let Some(op @ (Token::Times | Token::Divide | Token::Percent)) = self.peek() {
            self.pos += 1;
            let right = self.signed(0)?;
            self.binary += 1;
            if op == Token::Percent {
                value = value / 100.0 * right;
            } else if op == Token::Divide {
                if right == 0.0 {
                    return None;
                }
                value /= right;
            } else {
                value *= right;
            }
        }
        Some(value)
    }

    fn signed(&mut self, depth: u8) -> Option<f64> {
        let token = self.peek()?;
        self.pos += 1;
        match token {
            Token::Num(n) => Some(n),
            Token::Minus if depth < 2 => self.signed(depth + 1).map(|v| -v),
            Token::Plus if depth < 2 => self.signed(depth + 1),
            _ => None,
        }
    }
}

/// Zapis jako sestnactkove cislo (0x1F): "0x" na zacatku cisla, kde x neni nasobeni.
fn looks_like_hex(expr: &[char]) -> bool {
    expr.windows(2).enumerate().any(|(i, w)| {
        w[0] == '0' && matches!(w[1], 'x' | 'X') && (i == 0 || !(expr[i - 1].is_ascii_digit() || matches!(expr[i - 1], '.' | ',')))
    })
}

/// Zapis jako datum (5-3-2024, 10/3/2024, 2024.1.5): tri cela cisla se stejnym oddelovacem bez mezer.
fn looks_like_date(expr: &str) -> bool {
    ['-', '/', '.'].iter().any(|sep| {
        let parts: Vec<&str> = expr.split(*sep).collect();
        parts.len() == 3 && parts.iter().all(|p| !p.is_empty() && p.chars().all(|c| c.is_ascii_digit()))
    })
}

fn format_number(value: f64, decimal_comma: bool) -> Option<String> {
    if !value.is_finite() || value.abs() >= 1e15 {
        return None;
    }
    // Zaokrouhleni na 8 mist skryje chyby dvojkove aritmetiky (0,1 + 0,2 = 0,3).
    let scaled = (value * 1e8).round() / 1e8;
    let value = if scaled == 0.0 { 0.0 } else { scaled };
    let mut text = format!("{value:.8}");
    if text.contains('.') {
        text = text.trim_end_matches('0').trim_end_matches('.').to_string();
    }
    Some(if decimal_comma { text.replace('.', ",") } else { text })
}

/// Nabidka vysledku pro text pred kurzorem (i s rovnitkem na konci), nebo `None`.
pub fn offer(before: &str, decimal_comma: bool) -> Option<Offer> {
    let line = before.rsplit('\n').next().unwrap_or("");
    let all: Vec<char> = line.chars().collect();
    let truncated = all.len() > MAX_WINDOW;
    let chars = &all[all.len().saturating_sub(MAX_WINDOW)..];
    let blank = |c: &char| *c == ' ' || *c == '\u{00A0}' || *c == '\t';

    let mut end = chars.len();
    let trailing = chars.iter().rev().take_while(|c| blank(c)).count();
    end -= trailing;
    let equals = end > 0 && chars[end - 1] == '=';
    if equals {
        end -= 1;
        while end > 0 && blank(&chars[end - 1]) {
            end -= 1;
        }
    }
    let mut start = end;
    while start > 0 && in_expression(chars[start - 1]) {
        start -= 1;
    }
    // Vyraz zacinajici na hrane okna muze byt useknuty.
    if start == 0 && truncated {
        return None;
    }
    while start < end && blank(&chars[start]) {
        start += 1;
    }
    if start >= end || end - start > MAX_EXPR {
        return None;
    }
    // Pokracovani slova, adresy nebo identifikatoru neni priklad.
    if start > 0 {
        let prev = chars[start - 1];
        if prev.is_alphanumeric() || "_@#%:\\$&)".contains(prev) {
            return None;
        }
    }
    let last_word: String = chars[..end].iter().rev().take_while(|c| !blank(c)).collect::<Vec<_>>().into_iter().rev().collect();
    if last_word.contains("//") || last_word.contains("www.") || last_word.contains('@') {
        return None;
    }
    let expr: String = chars[start..end].iter().collect();
    if looks_like_date(&expr) || looks_like_hex(&chars[start..end]) {
        return None;
    }
    let list = tokens(&chars[start..end])?;
    let mut parser = Parser { tokens: &list, pos: 0, binary: 0 };
    let value = parser.sum()?;
    if parser.pos != list.len() || parser.binary == 0 {
        return None;
    }
    let result = format_number(value, decimal_comma)?;
    // Puvodni zapis zustava; rovnitko ani mezery se nezdvojuji.
    let lead = match (equals, trailing > 0) {
        (true, true) => "",
        (true, false) => " ",
        (false, true) => "= ",
        (false, false) => " = ",
    };
    Some(Offer { insert: format!("{lead}{result}"), key: format!("{expr}|{}|{trailing}", u8::from(equals)), result })
}

/// Pro JNI: `vysledek \t vlozit \t klic`, nebo prazdny retezec.
pub fn offer_encoded(before: &str, decimal_comma: bool) -> String {
    offer(before, decimal_comma).map(|o| format!("{}\t{}\t{}", o.result, o.insert, o.key)).unwrap_or_default()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn result(text: &str) -> Option<String> {
        offer(text, true).map(|o| o.result)
    }

    fn applied(text: &str) -> String {
        format!("{text}{}", offer(text, true).unwrap().insert)
    }

    #[test]
    fn inserts_keep_the_original_and_do_not_double_equals_or_spaces() {
        assert_eq!(applied("2+2"), "2+2 = 4");
        assert_eq!(applied("2+2 ="), "2+2 = 4");
        assert_eq!(applied("2+2 = "), "2+2 = 4");
        assert_eq!(applied("2+2 "), "2+2 = 4");
        assert_eq!(applied("Cena je 12,5 \u{00D7} 2 ="), "Cena je 12,5 \u{00D7} 2 = 25");
    }

    #[test]
    fn operators_precedence_and_decimals() {
        assert_eq!(result("2+3\u{00D7}4").as_deref(), Some("14"));
        assert_eq!(result("10 \u{00F7} 4").as_deref(), Some("2,5"));
        assert_eq!(result("2 \u{2212} 5").as_deref(), Some("-3"));
        assert_eq!(result("3*-2").as_deref(), Some("-6"));
        assert_eq!(result("-2 + 5").as_deref(), Some("3"));
        assert_eq!(result("0,1+0,2").as_deref(), Some("0,3"));
        assert_eq!(offer("0.1+0.2", false).unwrap().result, "0.3");
        assert_eq!(result("Ka\u{017E}d\u{00FD} zaplat\u{00ED} 360 / 3").as_deref(), Some("120"));
    }

    #[test]
    fn percent_of_a_number() {
        assert_eq!(result("10%250").as_deref(), Some("25"));
        assert_eq!(result("33%650").as_deref(), Some("214,5"));
        assert_eq!(result("10 % 250").as_deref(), Some("25"));
        assert_eq!(result("200 + 10%50").as_deref(), Some("205"));
        assert_eq!(applied("Ukázka procent = 33%650"), "Ukázka procent = 33%650 = 214,5");
        for text in ["50%", "%5", "10%%5", "sleva 20%", "100% jistota"] {
            assert_eq!(result(text), None, "{text}");
        }
    }

    #[test]
    fn letter_x_multiplies_like_the_asterisk() {
        assert_eq!(result("66,6x10").as_deref(), Some("666"));
        assert_eq!(result("66,6 x 10").as_deref(), Some("666"));
        assert_eq!(result("3 X 4").as_deref(), Some("12"));
        assert_eq!(result("2+3x4").as_deref(), Some("14"));
        assert_eq!(result("10x5").as_deref(), Some("50"));
        assert_eq!(applied("Ukázka násobení = 66,6x10"), "Ukázka násobení = 66,6x10 = 666");
        // x uvnitr slov, sestnactkova cisla a neuplne priklady nic nenabidnou
        for text in ["max 3", "0x10", "0X1F", "x 5", "10 x", "verze2x3", "Ahoj x3"] {
            assert_eq!(result(text), None, "{text}");
        }
    }

    #[test]
    fn invalid_incomplete_and_foreign_texts_give_nothing() {
        for text in [
            "", "5", "-5", "2+", "2+*3", "1/0", "3 / (1-1)", "2 3 + 1 2", "5-3-2024", "10/3/2024", "12.5.2024",
            "+420 777 123 456", "https://x.cz/3/4", "www.x.cz/1+1", "abc123-45", "verze1+1", "1,2,3+1",
            "2+2 = 4", "999999999999999999+1", "1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1",
        ] {
            assert_eq!(result(text), None, "{text}");
        }
    }

    #[test]
    fn stale_offer_has_a_different_key() {
        let first = offer("2+2", true).unwrap();
        assert_ne!(first.key, offer("2+3", true).unwrap().key);
        assert_ne!(first.key, offer("2+2 =", true).unwrap().key);
        assert!(offer("2+2x", true).is_none());
        // jen posledni radek
        assert_eq!(result("5+5\nahoj"), None);
        assert_eq!(result("ahoj\n5+5").as_deref(), Some("10"));
    }
}
