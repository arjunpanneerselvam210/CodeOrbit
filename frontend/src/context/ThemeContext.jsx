import { createContext, useContext, useEffect, useState } from "react";

const Context = createContext(null);
export const useTheme = () => useContext(Context);
export function ThemeProvider({ children }) {
  const [theme, setTheme] = useState(
    () => localStorage.getItem("codeorbit.theme") || "dark",
  );
  useEffect(() => {
    document.documentElement.classList.toggle("dark", theme === "dark");
    localStorage.setItem("codeorbit.theme", theme);
  }, [theme]);
  return (
    <Context.Provider value={{ theme, setTheme }}>{children}</Context.Provider>
  );
}
