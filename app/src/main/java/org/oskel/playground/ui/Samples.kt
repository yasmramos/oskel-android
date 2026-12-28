package org.oskel.playground.ui

/**
 * The programs the sheet offers. Each one is a whole session: the first line
 * may open a declaration the later lines close, which is exactly what the
 * session's continuation prompt is for.
 */
data class Sample(val name: String, val code: String)

val Samples: List<Sample> = listOf(
    Sample(
        name = "Hola",
        code = """
            var name = "mundo";
            print("Hola, ${'$'}{name}!");
        """.trimIndent(),
    ),
    Sample(
        name = "Fibonacci",
        code = """
            fn fib(n: int): int {
              if (n < 2) { return n; }
              return fib(n - 1) + fib(n - 2);
            }
            print(fib(20));
        """.trimIndent(),
    ),
    Sample(
        name = "Arrays",
        code = """
            let xs = [3, 1, 2];
            xs.sort();
            print(xs);
            print(xs.map((x) => x * 2));
            print(xs.sum());
        """.trimIndent(),
    ),
    Sample(
        name = "Mapas",
        code = """
            let m = {"nombre": "Oskel", "año": 2026};
            print(m.keys());
            print(m.get("nombre"));
        """.trimIndent(),
    ),
    Sample(
        name = "Clases",
        code = """
            class Point {
              x: int;
              y: int;

              fn init(x: int, y: int) {
                self.x = x;
                self.y = y;
              }

              fn lenSquared(): int {
                return self.x * self.x + self.y * self.y;
              }
            }
            let p = Point(3, 4);
            print(p.lenSquared());
        """.trimIndent(),
    ),
    Sample(
        name = "std.math",
        code = """
            import std.math;
            print(sqrt(2));
            print(PI);
        """.trimIndent(),
    ),
    Sample(
        name = "FizzBuzz",
        code = """
            for i in 1..=15 {
              if i % 15 == 0 { print("FizzBuzz"); }
              else if i % 3 == 0 { print("Fizz"); }
              else if i % 5 == 0 { print("Buzz"); }
              else { print(i); }
            }
        """.trimIndent(),
    ),
)
