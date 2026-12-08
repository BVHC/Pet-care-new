import * as React from "react"
import { cn } from "../../lib/utils"
import { DateInput } from "./date-input"

export interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {}

const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ className, type, ...props }, ref) => {
    if (type === "date" || type === "datetime-local") {
      return <DateInput mode={type === "date" ? "date" : "datetime-local"} ref={ref} className={className} {...props} />
    }
    return (
      <input
        type={type}
        className={cn(
          "input",
          className
        )}
        ref={ref}
        {...props}
      />
    )
  }
)
Input.displayName = "Input"

export { Input }
